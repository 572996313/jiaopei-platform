package com.cornerstone.core.system.service.impl;

import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.auth.scope.DataScopeApplier;
import com.cornerstone.core.auth.scope.DataScopeAssignment;
import com.cornerstone.core.auth.scope.DataScopeBinding;
import com.cornerstone.core.auth.scope.DataScopeColumnMode;
import com.cornerstone.core.auth.scope.DataScopeLevel;
import com.cornerstone.core.auth.scope.DataScopeResource;
import com.cornerstone.core.auth.scope.DataScopeResourceContributor;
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

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 通用单表接口接页面配置数据范围：查询/聚合/按ID读写/批量删除都要叠加同一套条件。
 */
class DynamicDataServiceImplScopeTest {

    private JdbcTemplate jdbcTemplate;
    private DynamicDataServiceImpl service;

    @BeforeEach
    void setUp() {
        jdbcTemplate = mock(JdbcTemplate.class);
        DynamicTableMapper mapper = mock(DynamicTableMapper.class);
        DynamicSchemaService schemaService = mock(DynamicSchemaService.class);

        DynamicTableEntity table = new DynamicTableEntity();
        table.setId(100L);
        table.setTableCode("demo");
        table.setPhysicalTable("demo_table");
        table.setStatus("active");
        when(mapper.selectOne(any())).thenReturn(table);
        when(schemaService.schema("demo_table")).thenReturn(schema());

        DataScopeResourceContributor contributor = () -> List.of(
            new DataScopeResource("demo_table", "演示表", List.of(
                new DataScopeBinding("CAMPUS", "campus_id", DataScopeColumnMode.DIRECT))));
        DataScopeResourceRegistry registry = new DataScopeResourceRegistry(List.of(contributor));
        DataScopeApplier applier = new DataScopeApplier(registry, List.of(
            new OrgDataScopeDimensionApplier(),
            new CampusDataScopeDimensionApplier(),
            new ClassDataScopeDimensionApplier()));
        service = new DynamicDataServiceImpl(jdbcTemplate, mapper, schemaService, registry, applier);
        authenticateRestricted();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void pageAppendsScopeConditionToPageCountAndAggregates() {
        when(jdbcTemplate.queryForList(anyString(), any(Object[].class)))
            .thenReturn(List.of(Map.of("id", 1L, "campus_id", 11L)),
                List.of(Map.of("agg_0", 11L)));
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), any(Object[].class)))
            .thenReturn(1L);

        PageResult<Map<String, Object>> page = service.page("demo",
            Map.of("aggregates", "[{\"field\":\"campus_id\",\"op\":\"sum\"}]"));

        assertTrue(page.total() == 1L);
        ArgumentCaptor<String> pageSql = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate, org.mockito.Mockito.times(2))
            .queryForList(pageSql.capture(), any(Object[].class));
        assertTrue(pageSql.getAllValues().get(0).contains("AND `campus_id` IN (11)"));
        assertTrue(pageSql.getAllValues().get(1).contains("AND `campus_id` IN (11)"));

        ArgumentCaptor<String> countSql = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).queryForObject(countSql.capture(), eq(Long.class), any(Object[].class));
        assertTrue(countSql.getValue().contains("AND `campus_id` IN (11)"));
    }

    @Test
    void getByIdOutsideScopeIsNotFound() {
        when(jdbcTemplate.queryForList(anyString(), any(Object[].class))).thenReturn(List.of());

        BusinessException ex = assertThrows(BusinessException.class,
            () -> service.getById("demo", 1L));
        assertTrue(ex.getMessage().contains("记录不存在"));

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).queryForList(sql.capture(), any(Object[].class));
        assertTrue(sql.getValue().contains("AND `campus_id` IN (11)"));
    }

    @Test
    void updateOutsideScopeIsNotFound() {
        when(jdbcTemplate.queryForList(anyString(), any(Object[].class))).thenReturn(List.of());

        assertThrows(BusinessException.class,
            () -> service.update("demo", 1L, Map.of("name", "张三")));
        verify(jdbcTemplate, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void updateRowCarriesScopeCondition() {
        when(jdbcTemplate.queryForList(anyString(), any(Object[].class)))
            .thenReturn(List.of(Map.of("id", 1L, "campus_id", 11L, "status", "active")));
        when(jdbcTemplate.update(anyString(), any(Object[].class))).thenReturn(1);

        assertDoesNotThrow(() -> service.update("demo", 1L, Map.of("name", "张三")));

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate, org.mockito.Mockito.times(1))
            .update(sql.capture(), any(Object[].class));
        assertTrue(sql.getValue().contains("AND `campus_id` IN (11)"));
    }

    @Test
    void batchDeleteRejectsWhenAnyRowOutsideScope() {
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), any(Object[].class)))
            .thenReturn(1L);

        BusinessException ex = assertThrows(BusinessException.class,
            () -> service.batchDelete("demo", List.of("1", "2")));
        assertTrue(ex.getMessage().contains("不在数据范围内"));

        ArgumentCaptor<String> countSql = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).queryForObject(countSql.capture(), eq(Long.class), any(Object[].class));
        assertTrue(countSql.getValue().contains("AND `campus_id` IN (11)"));
        verify(jdbcTemplate, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void batchDeleteCarriesScopeConditionWhenAllInScope() {
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), any(Object[].class)))
            .thenReturn(2L);
        when(jdbcTemplate.update(anyString(), any(Object[].class))).thenReturn(2);

        service.batchDelete("demo", List.of("1", "2"));

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).update(sql.capture(), any(Object[].class));
        assertTrue(sql.getValue().contains("AND `campus_id` IN (11)"));
    }

    private void authenticateRestricted() {
        AuthenticatedUser user = new AuthenticatedUser(1L, 5L, "operator",
            Set.of("PLATFORM_ADMIN"), Set.of(), Boolean.FALSE, "admin", null, null, null,
            Map.of("CAMPUS", new DataScopeAssignment(DataScopeLevel.CUSTOM, Set.of(11L))));
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }

    private static DynamicSchema schema() {
        List<DynamicColumnView> columns = new ArrayList<>();
        columns.add(column("id", "number", false, true));
        columns.add(column("status", "text", false, false));
        columns.add(column("name", "text", false, false));
        columns.add(column("age", "number", true, false));
        columns.add(column("campus_id", "number", true, false));
        for (String name : List.of("created_at", "created_by", "updated_at", "updated_by",
            "enabled_at", "enabled_by", "disabled_at", "disabled_by",
            "deleted", "deleted_at", "deleted_by")) {
            columns.add(column(name, name.endsWith("_at") ? "datetime" : "number", true, false));
        }
        return new DynamicSchema("demo_table", columns);
    }

    private static DynamicColumnView column(String name, String dataType,
                                            boolean nullable, boolean primaryKey) {
        return new DynamicColumnView(
            name,
            name,
            name,
            dataType,
            dataType,
            nullable,
            primaryKey,
            false,
            false,
            "text".equals(dataType) ? 64L : null,
            null,
            null,
            false,
            true,
            false,
            true,
            true,
            true);
    }
}
