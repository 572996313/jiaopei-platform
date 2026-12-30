package com.cornerstone.system.list;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cornerstone.core.auth.scope.DataScopeApplier;
import com.cornerstone.core.common.api.PageResult;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.model.QueryField;
import com.cornerstone.core.system.controller.GenericListController;
import com.cornerstone.core.system.dto.GenericListConditionQuery;
import com.cornerstone.core.system.dto.GenericListPageQuery;
import com.cornerstone.core.system.dto.ListConfigView;
import com.cornerstone.core.system.feature.GenericListHandlers;
import com.cornerstone.core.system.list.GenericListService;
import com.cornerstone.core.system.list.ListQueryContext;
import com.cornerstone.core.system.list.ListQueryEntityRegistry;
import com.cornerstone.core.system.list.ListQueryGuard;
import com.cornerstone.core.system.service.ListConfigService;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * 通用列表查询：模式校验、固定过滤、前置校验 hook、数据范围、conditions 白名单、
 * 配置默认排序与聚合统计都只依赖列表配置与实体元数据，不再为单个列表写 Wrapper。
 */
class GenericListServiceTest {

    private static final String TABLE = "test_generic_rows";
    private static final String RESOURCE = "test-generic-rows";

    private TestRowMapper mapper;
    private DataScopeApplier dataScopeApplier;
    private ListConfigService listConfigService;
    private Map<String, ListConfigView> configs;
    private GenericListService service;

    @BeforeEach
    void setUp() {
        mapper = mock(TestRowMapper.class);
        dataScopeApplier = mock(DataScopeApplier.class);
        listConfigService = mock(ListConfigService.class);
        configs = new HashMap<>();
        when(listConfigService.getByResourceCode(anyString()))
            .thenAnswer(invocation -> configs.get(invocation.getArgument(0)));
        service = serviceWithGuards();
    }

    @Test
    void genericHandlerConstantsMatchControllerReflection() throws Exception {
        assertThat(GenericListHandlers.PAGE_HANDLER_KEY)
            .isEqualTo(handlerKey(GenericListController.class.getMethod("page", String.class,
                GenericListPageQuery.class)));
        assertThat(GenericListHandlers.LIST_HANDLER_KEY)
            .isEqualTo(handlerKey(GenericListController.class.getMethod("list", String.class,
                GenericListConditionQuery.class)));
        assertThat(GenericListHandlers.ALL).hasSize(2);
    }

    @Test
    void pageAppliesFixedFiltersConditionsDefaultSortDataScopeAndAggregates() {
        configs.put(RESOURCE, config(RESOURCE, "{\"paged\":true}",
            "{\"fixedFilters\":["
                + "{\"type\":\"ORG_SCOPE\",\"subject\":\"测试数据\"},"
                + "{\"type\":\"PARAM_EQ\",\"param\":\"status\",\"field\":\"status\",\"valueType\":\"STRING\"}"
                + "],\"defaultSorts\":[{\"field\":\"sortNo\",\"order\":\"asc\"}]}",
            TABLE));

        AtomicReference<QueryWrapper<TestRow>> pageWrapper = new AtomicReference<>();
        AtomicReference<QueryWrapper<TestRow>> aggregateWrapper = new AtomicReference<>();
        doAnswer(invocation -> {
            Page<TestRow> page = invocation.getArgument(0);
            page.setRecords(List.of(row(1L, "张三")));
            page.setTotal(1);
            pageWrapper.set(invocation.getArgument(1));
            return page;
        }).when(mapper).selectPage(any(Page.class), any(QueryWrapper.class));
        doAnswer(invocation -> {
            aggregateWrapper.set(invocation.getArgument(0));
            return List.of(Map.of("agg_0", new BigDecimal("12.50")));
        }).when(mapper).selectMaps(any(QueryWrapper.class));

        GenericListPageQuery query = new GenericListPageQuery();
        query.setInstitutionId("100");
        query.setStatus("active");
        query.setConditions("[{\"field\":\"name\",\"op\":\"contains\",\"value\":\"张\"}]");
        query.setAggregates("[{\"field\":\"amount\",\"op\":\"sum\"}]");

        PageResult<Object> result = service.page(RESOURCE, query);

        assertThat(result.records()).hasSize(1);
        assertThat(result.total()).isEqualTo(1);
        assertThat(result.aggregates()).containsEntry("amount", new BigDecimal("12.50"));

        QueryWrapper<TestRow> wrapper = pageWrapper.get();
        String sql = wrapper.getSqlSegment();
        assertThat(sql).contains("institution_id =", "status =", "name LIKE");
        assertThat(wrapper.getParamNameValuePairs().values())
            .contains(100L, "active");
        assertThat(orderBySql(wrapper)).isEqualTo("sort_no ASC,id ASC");
        // 分页查询与聚合统计各构建一次 WHERE，数据范围两边都必须生效
        verify(dataScopeApplier, times(2)).apply(any(QueryWrapper.class), eq(TABLE));

        QueryWrapper<TestRow> aggregate = aggregateWrapper.get();
        assertThat(aggregate.getSqlSelect()).isEqualTo("SUM(amount) AS agg_0");
        String aggregateSql = aggregate.getSqlSegment();
        assertThat(aggregateSql).contains("institution_id =", "status =", "name LIKE");
        assertThat(aggregate.getExpression().getOrderBy()).isEmpty();
    }

    /**
     * 关键字配置驱动：query_json 里 field=keyword 控件的 keywordFields 声明匹配字段，
     * 配置了什么就匹配什么；未配置时关键字不生效（不再回退实体 keyword=true 候选集）。
     */
    @Test
    void keywordMatchesOnlyConfiguredFields() {
        configs.put(RESOURCE, configWithQueryJson("[{\"field\":\"keyword\",\"label\":\"关键字\","
            + "\"type\":\"input\",\"keywordFields\":[\"status\"]}]"));
        GenericListPageQuery query = new GenericListPageQuery();
        query.setKeyword("张");
        AtomicReference<QueryWrapper<TestRow>> wrapperRef = new AtomicReference<>();
        doAnswer(invocation -> {
            wrapperRef.set(invocation.getArgument(1));
            Page<TestRow> page = invocation.getArgument(0);
            page.setRecords(List.of());
            return page;
        }).when(mapper).selectPage(any(Page.class), any(QueryWrapper.class));

        service.page(RESOURCE, query);

        String sql = wrapperRef.get().getSqlSegment();
        // TestRow 的 name 标了 keyword=true，但配置只声明了 status——只匹配配置声明的字段
        assertThat(sql).contains("status LIKE");
        assertThat(sql).doesNotContain("name LIKE");

        // 未配置 keywordFields：keyword 静默不生效（显式优先）
        configs.put(RESOURCE, configWithQueryJson("[{\"field\":\"keyword\",\"label\":\"关键字\",\"type\":\"input\"}]"));
        service.page(RESOURCE, query);
        assertThat(wrapperRef.get().getSqlSegment()).doesNotContain("LIKE");

        // 配置声明了不存在的字段：中文 400 并列出可选值
        configs.put(RESOURCE, configWithQueryJson("[{\"field\":\"keyword\",\"label\":\"关键字\","
            + "\"type\":\"input\",\"keywordFields\":[\"nope\"]}]"));
        assertThatThrownBy(() -> service.page(RESOURCE, query))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("不支持的关键字匹配字段：nope");
    }

    /** 带 query_json 的测试配置：第 11 参是查询条件配置（关键字匹配字段从这里读） */
    private static ListConfigView configWithQueryJson(String queryJson) {
        return new ListConfigView(1L, RESOURCE, "测试列表", null,
            "/system/lists/" + RESOURCE + "/page", TABLE, null, null,
            10, "[]", queryJson, null, null, "{\"paged\":true}", null, null, "active", null);
    }

    @Test
    void conditionsCannotQueryExcludedColumns() {
        configs.put(RESOURCE, config(RESOURCE, "{\"paged\":true}",
            "{\"fixedFilters\":[{\"type\":\"ORG_SCOPE\",\"subject\":\"测试数据\"}]}"));

        GenericListPageQuery query = new GenericListPageQuery();
        query.setInstitutionId("100");
        // 机构列属于固定过滤范围，整表开放模式不开放给客户端 conditions
        query.setConditions("[{\"field\":\"institutionId\",\"op\":\"eq\",\"values\":[\"100\"]}]");

        assertThatThrownBy(() -> service.page(RESOURCE, query))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("不支持的查询字段：institutionId");
        verify(mapper, never()).selectPage(any(Page.class), any(QueryWrapper.class));
    }

    @Test
    void pageRejectsListOnlyResourceAndListRejectsPagedResource() {
        configs.put("list-only", config("list-only", "{\"paged\":false}", null));
        configs.put(RESOURCE, config(RESOURCE, "{\"paged\":true}", null));

        assertThatThrownBy(() -> service.page("list-only", new GenericListPageQuery()))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("全量模式");
        assertThatThrownBy(() -> service.list(RESOURCE, new GenericListConditionQuery()))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("分页模式");
        verify(mapper, never()).selectPage(any(Page.class), any(QueryWrapper.class));
        verify(mapper, never()).selectList(any(QueryWrapper.class));
    }

    @Test
    void listModeUsesParamEqAndReturnsFullArray() {
        configs.put("list-only", config("list-only", "{\"paged\":false}",
            "{\"fixedFilters\":["
                + "{\"type\":\"PARAM_EQ\",\"param\":\"institutionId\",\"field\":\"institutionId\","
                + "\"valueType\":\"LONG\"}],\"defaultSorts\":[{\"field\":\"sortNo\",\"order\":\"asc\"}]}"));
        AtomicReference<QueryWrapper<TestRow>> listWrapper = new AtomicReference<>();
        doAnswer(invocation -> {
            listWrapper.set(invocation.getArgument(0));
            return List.of(row(1L, "李四"));
        }).when(mapper).selectList(any(QueryWrapper.class));

        GenericListConditionQuery query = new GenericListConditionQuery();
        query.setInstitutionId("200");

        List<Object> rows = service.list("list-only", query);

        assertThat(rows).hasSize(1);
        QueryWrapper<TestRow> wrapper = listWrapper.get();
        String sql = wrapper.getSqlSegment();
        assertThat(sql).contains("institution_id =");
        assertThat(wrapper.getParamNameValuePairs().values()).contains(200L);
        assertThat(orderBySql(wrapper)).isEqualTo("sort_no ASC,id ASC");
        verify(dataScopeApplier, never()).apply(any(QueryWrapper.class), anyString());
    }

    @Test
    void preGuardCanNarrowWrapperOrReturnEmptyResult() {
        configs.put("guarded", config("guarded", "{\"paged\":true}",
            "{\"preGuard\":\"NARROW_GUARD\"}"));
        ListQueryGuard narrow = new ListQueryGuard() {
            @Override
            public String key() {
                return "NARROW_GUARD";
            }

            @Override
            public boolean apply(ListQueryContext context) {
                context.wrapper().eq(context.definition().column("status"), "active");
                return true;
            }
        };
        service = serviceWithGuards(narrow);
        AtomicReference<QueryWrapper<TestRow>> wrapperRef = new AtomicReference<>();
        doAnswer(invocation -> {
            wrapperRef.set(invocation.getArgument(1));
            Page<TestRow> page = invocation.getArgument(0);
            page.setRecords(List.of());
            return page;
        }).when(mapper).selectPage(any(Page.class), any(QueryWrapper.class));

        service.page("guarded", new GenericListPageQuery());
        assertThat(wrapperRef.get().getSqlSegment()).contains("status =");
        assertThat(wrapperRef.get().getParamNameValuePairs().values()).contains("active");

        configs.put("blocked", config("blocked", "{\"paged\":true}",
            "{\"preGuard\":\"EMPTY_GUARD\"}"));
        ListQueryGuard empty = new ListQueryGuard() {
            @Override
            public String key() {
                return "EMPTY_GUARD";
            }

            @Override
            public boolean apply(ListQueryContext context) {
                return false;
            }
        };
        service = serviceWithGuards(empty);
        TestRowMapper freshMapper = mock(TestRowMapper.class);
        service = new GenericListService(listConfigService,
            new ListQueryEntityRegistry(List.<BaseMapper<?>>of(freshMapper), null, null, null),
            dataScopeApplier, List.of(empty), new ObjectMapper(), null, List.of(), null);

        PageResult<Object> result = service.page("blocked", new GenericListPageQuery());

        assertThat(result.records()).isEmpty();
        assertThat(result.total()).isZero();
        verify(freshMapper, never()).selectPage(any(Page.class), any(QueryWrapper.class));
    }

    @Test
    void preGuardCanReadBusinessRequestParamsWithoutCoreDeclaringThem() {
        configs.put("guarded-param", config("guarded-param", "{\"paged\":true}",
            "{\"preGuard\":\"CAMPUS_GUARD\"}"));
        ListQueryGuard guard = new ListQueryGuard() {
            @Override
            public String key() {
                return "CAMPUS_GUARD";
            }

            @Override
            public boolean apply(ListQueryContext context) {
                String campusId = context.param("campusId");
                if (campusId == null) {
                    return true;
                }
                context.wrapper().eq(context.definition().column("campusId"), Long.parseLong(campusId));
                return true;
            }
        };
        service = serviceWithGuards(guard);
        AtomicReference<QueryWrapper<TestRow>> wrapperRef = new AtomicReference<>();
        doAnswer(invocation -> {
            wrapperRef.set(invocation.getArgument(1));
            Page<TestRow> page = invocation.getArgument(0);
            page.setRecords(List.of());
            return page;
        }).when(mapper).selectPage(any(Page.class), any(QueryWrapper.class));

        service.page("guarded-param", new GenericListPageQuery(), Map.of("campusId", "42"));

        assertThat(wrapperRef.get().getSqlSegment()).contains("campus_id =");
        assertThat(wrapperRef.get().getParamNameValuePairs().values()).contains(42L);
    }

    @Test
    void paramEqRejectsBusinessParameterNames() {
        configs.put("bad-param", config("bad-param", "{\"paged\":true}",
            "{\"fixedFilters\":[{\"type\":\"PARAM_EQ\",\"param\":\"campusId\","
                + "\"field\":\"campusId\",\"valueType\":\"LONG\"}]}"));

        assertThatThrownBy(() -> service.page("bad-param", new GenericListPageQuery()))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("只支持 institutionId、status");
    }

    @Test
    void missingGuardOrUnknownTableOrInvalidMetaFailsWithChineseMessage() {
        configs.put("missing-guard", config("missing-guard", "{\"paged\":true}",
            "{\"preGuard\":\"NOT_REGISTERED\"}"));
        assertThatThrownBy(() -> service.page("missing-guard", new GenericListPageQuery()))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("未注册的前置校验 hook");

        ListConfigView unknownTable = new ListConfigView(1L, "unknown-table", "未知表", null,
            "/system/lists/unknown-table/page", "not_registered_table", null, null, 10,
            "[]", "[]", null, null, null, null, null, "active", null);
        configs.put("unknown-table", unknownTable);
        assertThatThrownBy(() -> service.page("unknown-table", new GenericListPageQuery()))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("未注册实体或 Mapper");

        configs.put("bad-meta", config("bad-meta", "{\"paged\":true}",
            "{\"fixedFilters\":[{\"type\":\"UNKNOWN\"}]}"));
        assertThatThrownBy(() -> service.page("bad-meta", new GenericListPageQuery()))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("fixedFilters[0].type");
    }

    private GenericListService serviceWithGuards(ListQueryGuard... guards) {
        ListQueryEntityRegistry registry =
            new ListQueryEntityRegistry(List.<BaseMapper<?>>of(mapper), null, null, null);
        return new GenericListService(listConfigService, registry, dataScopeApplier,
            List.of(guards), new ObjectMapper(), null, List.of(), null);
    }

    /**
     * schema 通道端到端：registry 命中只读视图登记 → fromSchema 推导能力 →
     * 网关执行裸 SELECT。行为与实体通道一致（ORG_SCOPE、conditions、默认序）。
     */
    @Test
    void schemaChannelServesReadonlyViewThroughGateway() {
        configs.put("view-resource", config("view-resource", "{\"paged\":true}",
            "{\"fixedFilters\":[{\"type\":\"ORG_SCOPE\",\"subject\":\"名册\"}],"
                + "\"defaultSorts\":[{\"field\":\"joinedAt\",\"order\":\"desc\"},{\"field\":\"id\",\"order\":\"desc\"}]}",
            "v_demo_roster"));

        com.cornerstone.core.system.mapper.DynamicTableMapper dynamicTableMapper =
            mock(com.cornerstone.core.system.mapper.DynamicTableMapper.class);
        com.cornerstone.core.system.mapper.SchemaListQueryMapper schemaQueryMapper =
            mock(com.cornerstone.core.system.mapper.SchemaListQueryMapper.class);
        com.cornerstone.core.system.service.DynamicSchemaService schemaService =
            mock(com.cornerstone.core.system.service.DynamicSchemaService.class);

        com.cornerstone.core.system.domain.entity.DynamicTableEntity registration =
            new com.cornerstone.core.system.domain.entity.DynamicTableEntity();
        registration.setTableCode("demo-roster");
        registration.setPhysicalTable("v_demo_roster");
        registration.setTableKind("VIEW_READONLY");
        registration.setStatus("active");
        when(dynamicTableMapper.selectOne(any())).thenReturn(registration);
        when(schemaService.viewColumns("v_demo_roster")).thenReturn(List.of(
            new com.cornerstone.core.system.dto.DynamicColumnView("id", "id", "名册行ID",
                "number", "bigint(20)", false, true, false, false, null, null, null,
                true, true, false, true, true, false),
            new com.cornerstone.core.system.dto.DynamicColumnView("institution_id",
                "institutionId", "机构ID", "number", "bigint(20)", false, false, false, false,
                null, null, null, false, true, false, true, true, true),
            new com.cornerstone.core.system.dto.DynamicColumnView("student_name",
                "studentName", "学员姓名", "text", "varchar(64)", true, false, false, false,
                null, null, null, false, true, true, true, true, true),
            new com.cornerstone.core.system.dto.DynamicColumnView(
                "joined_at", "joinedAt", "入班日期", "date", "date", true, false, false, false,
                null, null, null, false, true, false, true, true, true)));
        doAnswer(invocation -> {
            Page<TestRow> page = invocation.getArgument(0);
            @SuppressWarnings("unchecked")
            List<TestRow> records = (List<TestRow>) (List<?>) List.of(Map.of("id", 1L,
                "studentName", "廖一"));
            page.setRecords(records);
            page.setTotal(1);
            return page;
        }).when(schemaQueryMapper).selectSchemaPage(any(Page.class), anyString(), anyString(),
            any(QueryWrapper.class));

        ListQueryEntityRegistry registry = new ListQueryEntityRegistry(
            List.<BaseMapper<?>>of(), dynamicTableMapper, schemaQueryMapper, schemaService);
        service = new GenericListService(listConfigService, registry, dataScopeApplier,
            List.of(), new ObjectMapper(), null, List.of(), null);

        GenericListPageQuery query = new GenericListPageQuery();
        query.setInstitutionId("100");
        query.setConditions("[{\"field\":\"studentName\",\"op\":\"contains\",\"value\":\"廖\"}]");
        PageResult<Object> result = service.page("view-resource", query);

        assertThat(result.records()).hasSize(1);
        assertThat(result.total()).isEqualTo(1);
        org.mockito.ArgumentCaptor<QueryWrapper<Object>> viewWrapper =
            org.mockito.ArgumentCaptor.forClass((Class) QueryWrapper.class);
        verify(schemaQueryMapper).selectSchemaPage(any(Page.class),
            eq("v_demo_roster"), anyString(), viewWrapper.capture());
        String sql = viewWrapper.getValue().getSqlSegment();
        // ORG_SCOPE 收窄与 conditions 都套在视图外层，列名来自 INFORMATION_SCHEMA 事实
        assertThat(sql).contains("institution_id =");
        assertThat(sql).contains("student_name LIKE");
        assertThat(sql).contains("joined_at DESC");
        assertThat(viewWrapper.getValue().getParamNameValuePairs().values())
            .contains(100L, "%廖%");
    }

    private static ListConfigView config(String resourceCode, String pageJson, String queryMetaJson) {
        return config(resourceCode, pageJson, queryMetaJson, null);
    }

    private static ListConfigView config(String resourceCode, String pageJson,
                                         String queryMetaJson, String dataScopeResourceKey) {
        return new ListConfigView(1L, resourceCode, "测试列表", null,
            "/system/lists/" + resourceCode + "/page", TABLE, dataScopeResourceKey, queryMetaJson,
            10, "[]", "[]", null, null, pageJson, null, null, "active", null);
    }

    private static TestRow row(Long id, String name) {
        TestRow row = new TestRow();
        row.id = id;
        row.name = name;
        return row;
    }

    private static String orderBySql(QueryWrapper<?> wrapper) {
        return wrapper.getExpression().getOrderBy().stream()
            .map(segment -> segment.getSqlSegment())
            .collect(Collectors.joining(","));
    }

    private static String handlerKey(Method method) {
        return method.getDeclaringClass().getName() + "#" + method.getName() + "("
            + Arrays.stream(method.getParameterTypes()).map(Class::getName)
                .collect(Collectors.joining(",")) + ")";
    }

    interface TestRowMapper extends BaseMapper<TestRow> {
    }

    @TableName(TABLE)
    static class TestRow {

        @TableId
        private Long id;
        private Long institutionId;
        private Long campusId;
        @QueryField(keyword = true)
        private String name;
        private String status;
        private Integer sortNo;
        private BigDecimal amount;
    }
}
