package com.cornerstone.core.system.service.impl;

import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.auth.scope.DataScopeApplier;
import com.cornerstone.core.auth.scope.DataScopeResourceRegistry;
import com.cornerstone.core.common.api.PageResult;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.system.domain.entity.DynamicTableEntity;
import com.cornerstone.core.system.dto.DynamicColumnView;
import com.cornerstone.core.system.dto.DynamicSchema;
import com.cornerstone.core.system.mapper.DynamicTableMapper;
import com.cornerstone.core.system.service.DynamicSchemaService;
import com.cornerstone.core.tenant.service.support.OrgDataScopeDimensionApplier;
import com.cornerstone.module.education.support.ClassDataScopeDimensionApplier;
import com.cornerstone.module.organization.service.support.CampusDataScopeDimensionApplier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 通用单表接口：重点锁「审计列由接口填、请求字段必须过白名单、启停两对时间互不清空」。
 */
class DynamicDataServiceImplTest {

    private static final Set<String> RESERVED = Set.of(
        "id", "status",
        "created_at", "created_by", "updated_at", "updated_by",
        "enabled_at", "enabled_by", "disabled_at", "disabled_by",
        "deleted", "deleted_at", "deleted_by");

    private JdbcTemplate jdbcTemplate;
    private DynamicDataServiceImpl service;

    @BeforeEach
    void setUp() {
        jdbcTemplate = mock(JdbcTemplate.class);
        DynamicTableMapper mapper = mock(DynamicTableMapper.class);
        DynamicSchemaService schemaService = mock(DynamicSchemaService.class);

        DynamicTableEntity table = new DynamicTableEntity();
        table.setTableCode("demo");
        table.setPhysicalTable("demo_table");
        table.setStatus("active");
        when(mapper.selectOne(any())).thenReturn(table);
        when(schemaService.schema("demo_table")).thenReturn(schema());

        DataScopeResourceRegistry registry = new DataScopeResourceRegistry(List.of());
        DataScopeApplier applier = new DataScopeApplier(registry, List.of(
            new OrgDataScopeDimensionApplier(),
            new CampusDataScopeDimensionApplier(),
            new ClassDataScopeDimensionApplier()));
        service = new DynamicDataServiceImpl(jdbcTemplate, mapper, schemaService, registry, applier);
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(
                new AuthenticatedUser(9L, 5L, "admin", Set.of("PLATFORM_ADMIN"),
                    false, "admin"),
                "token", Set.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void createFillsAuditColumnsAndStatus() {
        when(jdbcTemplate.update(anyString(), any(Object[].class))).thenReturn(1);
        when(jdbcTemplate.queryForList(anyString(), any(Object[].class)))
            .thenReturn(List.of(Map.of("id", 1L, "name", "张三", "status", "active")));

        Map<String, Object> result = service.create("demo", Map.of("name", "张三", "age", 18));

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(jdbcTemplate).update(sql.capture(), args.capture());

        assertTrue(sql.getValue().startsWith("INSERT INTO `demo_table`"));
        List<Object> values = List.of(args.getValue());
        assertTrue(values.contains("张三"));
        assertTrue(values.contains(9L));
        assertTrue(values.contains("active"));
        assertTrue(values.contains(0));
        assertEquals("张三", result.get("name"));
    }

    @Test
    void createRejectsUnknownField() {
        BusinessException ex = assertThrows(BusinessException.class,
            () -> service.create("demo", Map.of("unknown", "x")));
        assertTrue(ex.getMessage().contains("不支持的字段"));
    }

    @Test
    void createRejectsMissingRequiredField() {
        BusinessException ex = assertThrows(BusinessException.class,
            () -> service.create("demo", Map.of("age", 18)));
        assertTrue(ex.getMessage().contains("不能为空"));
    }

    @Test
    void pageUsesWhitelistedColumnsAndPaging() {
        when(jdbcTemplate.queryForList(anyString(), any(Object[].class)))
            .thenReturn(List.of(Map.of("id", 1L, "name", "张三")));
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), any(Object[].class)))
            .thenReturn(2L);

        PageResult<Map<String, Object>> page = service.page("demo",
            Map.of("page", "1", "pageSize", "20", "keyword", "张",
                "sortField", "name", "sortOrder", "desc"));

        assertEquals(2L, page.total());
        assertEquals(1, page.records().size());
        assertEquals("张三", page.records().get(0).get("name"));

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).queryForList(sql.capture(), any(Object[].class));
        assertTrue(sql.getValue().contains("ORDER BY `name` DESC"));
        assertTrue(sql.getValue().contains("LIMIT ? OFFSET ?"));
    }

    @Test
    void pageComputesAggregatesOverAllFilteredRows() {
        when(jdbcTemplate.queryForList(anyString(), any(Object[].class)))
            .thenReturn(List.of(Map.of("id", 1L, "name", "张三", "age", 18)),
                List.of(Map.of("agg_0", 54L)));
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), any(Object[].class)))
            .thenReturn(2L);

        PageResult<Map<String, Object>> page = service.page("demo", Map.of(
            "keyword", "张",
            "aggregates", "[{\"field\":\"age\",\"op\":\"sum\"}]"));

        assertEquals(54L, page.aggregates().get("age"));

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate, times(2)).queryForList(sql.capture(), any(Object[].class));
        String aggregateSql = sql.getAllValues().get(1);
        // 聚合与分页共用同一套筛选条件,但不带排序和分页
        assertTrue(aggregateSql.startsWith("SELECT SUM(`age`) AS agg_0 FROM `demo_table`"));
        assertTrue(aggregateSql.contains("`deleted` = 0"));
        assertFalse(aggregateSql.contains("LIMIT"));
        assertFalse(aggregateSql.contains("ORDER BY"));
    }

    @Test
    void pageParsesJsonColumnIntoArray() {
        when(jdbcTemplate.queryForList(anyString(), any(Object[].class)))
            .thenReturn(List.of(Map.of("id", 1L, "tags", "[\"重点\",\"续费\"]")));
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), any(Object[].class)))
            .thenReturn(1L);

        PageResult<Map<String, Object>> page = service.page("demo", Map.of());

        assertEquals(List.of("重点", "续费"), page.records().get(0).get("tags"));
    }

    @Test
    void pageRejectsAggregateOnTextField() {
        BusinessException ex = assertThrows(BusinessException.class,
            () -> service.page("demo", Map.of(
                "aggregates", "[{\"field\":\"name\",\"op\":\"sum\"}]")));
        assertTrue(ex.getMessage().contains("不是数值列"));
    }

    @Test
    void pageRejectsUnknownAggregateField() {
        BusinessException ex = assertThrows(BusinessException.class,
            () -> service.page("demo", Map.of(
                "aggregates", "[{\"field\":\"unknown\",\"op\":\"sum\"}]")));
        assertTrue(ex.getMessage().contains("不支持的聚合字段"));
    }

    @Test
    void pageRejectsUnsupportedAggregateOp() {
        BusinessException ex = assertThrows(BusinessException.class,
            () -> service.page("demo", Map.of(
                "aggregates", "[{\"field\":\"age\",\"op\":\"max\"}]")));
        assertTrue(ex.getMessage().contains("统计方式不支持"));
    }

    @Test
    void pageRejectsUnknownFilterField() {
        BusinessException ex = assertThrows(BusinessException.class,
            () -> service.page("demo", Map.of("unknown", "x")));
        assertTrue(ex.getMessage().contains("不支持的筛选字段"));
    }

    @Test
    void deleteFillsDeletedAudit() {
        when(jdbcTemplate.queryForList(anyString(), any(Object[].class)))
            .thenReturn(List.of(Map.of("id", 1L, "status", "active")));
        when(jdbcTemplate.update(anyString(), any(Object[].class))).thenReturn(1);

        service.delete("demo", 1L);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(jdbcTemplate).update(sql.capture(), args.capture());

        assertTrue(sql.getValue().contains("`deleted` = 1"));
        assertTrue(sql.getValue().contains("`deleted_by` = ?"));
        assertTrue(List.of(args.getValue()).contains(9L));
    }

    @Test
    void updateStatusRecordsEventButKeepsOppositePair() {
        when(jdbcTemplate.queryForList(anyString(), any(Object[].class)))
            .thenReturn(List.of(Map.of("id", 1L, "status", "active")));
        when(jdbcTemplate.update(anyString(), any(Object[].class))).thenReturn(1);

        service.updateStatus("demo", 1L, "disabled");

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(jdbcTemplate).update(sql.capture(), args.capture());

        assertTrue(sql.getValue().contains("`disabled_at` = ?"));
        assertTrue(sql.getValue().contains("`disabled_by` = ?"));
        assertFalse(sql.getValue().contains("`enabled_at`"));
        assertFalse(sql.getValue().contains("`enabled_by`"));
        assertTrue(List.of(args.getValue()).contains(9L));
    }

    private static DynamicSchema schema() {
        List<DynamicColumnView> columns = new ArrayList<>();
        columns.add(column("id", "number", false, true));
        columns.add(column("status", "text", false, false));
        columns.add(column("name", "text", false, false));
        columns.add(column("age", "number", true, false));
        columns.add(jsonColumn("tags"));
        for (String name : List.of("created_at", "created_by", "updated_at", "updated_by",
            "enabled_at", "enabled_by", "disabled_at", "disabled_by",
            "deleted", "deleted_at", "deleted_by")) {
            columns.add(column(name, name.endsWith("_at") ? "datetime" : "number", true, false));
        }
        return new DynamicSchema("demo_table", columns);
    }

    private static DynamicColumnView jsonColumn(String name) {
        return new DynamicColumnView(
            name,
            DynamicSchemaServiceImpl.toCamel(name),
            name,
            "text",
            "json",
            true,
            false,
            false,
            false,
            null,
            null,
            null,
            false,
            true,
            false,
            true,
            true,
            true);
    }

    @Test
    void 只读视图登记拒绝动态数据接口() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        DynamicTableMapper mapper = mock(DynamicTableMapper.class);
        DynamicTableEntity viewTable = new DynamicTableEntity();
        viewTable.setTableCode("demo-roster");
        viewTable.setPhysicalTable("v_class_roster");
        viewTable.setTableKind(DynamicTableEntity.KIND_VIEW_READONLY);
        viewTable.setTableName("班级名册");
        viewTable.setStatus("active");
        when(mapper.selectOne(any())).thenReturn(viewTable);
        DynamicDataServiceImpl service = new DynamicDataServiceImpl(jdbcTemplate, mapper,
            mock(DynamicSchemaService.class), new DataScopeResourceRegistry(List.of()),
            new DataScopeApplier(new DataScopeResourceRegistry(List.of()), List.of()));

        // 读写都拦：给正确通道指引，而不是让 13 系统列校验的报错误导客户
        BusinessException exception = assertThrows(BusinessException.class,
            () -> service.page("demo-roster", Map.of()));
        assertTrue(exception.getMessage().contains("只读视图"), exception.getMessage());
        assertTrue(exception.getMessage().contains("通用列表"), exception.getMessage());
        assertTrue(exception.getMessage().contains("v_class_roster"), exception.getMessage());
    }

    private static DynamicColumnView column(String name, String dataType,
                                            boolean nullable, boolean primaryKey) {
        boolean reserved = RESERVED.contains(name);
        return new DynamicColumnView(
            name,
            DynamicSchemaServiceImpl.toCamel(name),
            name,
            dataType,
            dataType,
            nullable,
            primaryKey,
            false,
            reserved,
            "text".equals(dataType) ? 64L : null,
            null,
            null,
            reserved,
            true,
            !reserved && "text".equals(dataType),
            true,
            true,
            !reserved);
    }
}
