package com.cornerstone.core.system.service.impl;

import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.auth.scope.DataScopeApplier;
import com.cornerstone.core.auth.scope.DataScopeResource;
import com.cornerstone.core.auth.scope.DataScopeResourceRegistry;
import com.cornerstone.core.auth.scope.RoleDataScopeDimension;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.system.domain.entity.DataScopeResourceBindingEntity;
import com.cornerstone.core.system.domain.entity.DataScopeResourceEntity;
import com.cornerstone.core.system.domain.entity.DynamicTableEntity;
import com.cornerstone.core.system.dto.DataScopeConfigSaveRequest;
import com.cornerstone.core.system.dto.DataScopeConfigView;
import com.cornerstone.core.system.dto.DynamicColumnView;
import com.cornerstone.core.system.dto.DynamicSchema;
import com.cornerstone.core.system.mapper.DataScopeResourceBindingMapper;
import com.cornerstone.core.system.mapper.DataScopeResourceMapper;
import com.cornerstone.core.system.mapper.DynamicTableMapper;
import com.cornerstone.core.system.service.DynamicSchemaService;
import com.cornerstone.core.tenant.service.support.OrgDataScopeDimensionApplier;
import com.cornerstone.module.education.support.ClassDataScopeDimensionApplier;
import com.cornerstone.module.organization.service.support.CampusDataScopeDimensionApplier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 动态表数据范围配置：校验口径、整体替换保存、清除与删除登记联动。
 */
class DataScopeConfigServiceImplTest {

    private DynamicTableMapper dynamicTableMapper;
    private DynamicSchemaService dynamicSchemaService;
    private DataScopeResourceMapper resourceMapper;
    private DataScopeResourceBindingMapper bindingMapper;
    private DataScopeConfigServiceImpl service;
    private DynamicTableEntity table;
    private final List<DataScopeResourceBindingEntity> savedBindings = new ArrayList<>();
    private final AtomicReference<DataScopeResourceEntity> savedResource = new AtomicReference<>();

    @BeforeEach
    void setUp() {
        dynamicTableMapper = mock(DynamicTableMapper.class);
        dynamicSchemaService = mock(DynamicSchemaService.class);
        resourceMapper = mock(DataScopeResourceMapper.class);
        bindingMapper = mock(DataScopeResourceBindingMapper.class);

        table = new DynamicTableEntity();
        table.setId(100L);
        table.setTableCode("demo");
        table.setPhysicalTable("demo_table");
        table.setTableName("演示表");
        when(dynamicTableMapper.selectById(100L)).thenReturn(table);
        when(dynamicTableMapper.selectOne(any())).thenReturn(table);
        when(dynamicSchemaService.schema("demo_table")).thenReturn(schema());

        when(resourceMapper.selectOne(any())).thenAnswer(invocation -> savedResource.get());
        doAnswer(invocation -> {
            DataScopeResourceEntity entity = invocation.getArgument(0);
            entity.setId(500L);
            savedResource.set(entity);
            return 1;
        }).when(resourceMapper).insert(any(DataScopeResourceEntity.class));
        when(bindingMapper.insert(any(DataScopeResourceBindingEntity.class))).thenAnswer(invocation -> {
            DataScopeResourceBindingEntity entity = invocation.getArgument(0);
            savedBindings.add(entity);
            return 1;
        });
        when(bindingMapper.selectList(any())).thenAnswer(invocation -> List.copyOf(savedBindings));

        service = buildService(new DataScopeResourceRegistry(List.of()));
        authenticate();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void getListsOnlyDimensionsWithApplierAndNumericColumns() {
        DataScopeConfigView view = service.get(100L);

        assertFalse(view.configured());
        assertEquals("demo_table", view.resourceKey());
        assertEquals(List.of("ORG", "CAMPUS", "CLASS"),
            view.dimensions().stream().map(item -> item.dimensionKey()).toList());
        assertEquals(List.of("DIRECT"),
            view.dimensions().stream().filter(item -> "ORG".equals(item.dimensionKey()))
                .findFirst().orElseThrow().supportedModes());
        assertTrue(view.columns().stream().allMatch(column -> "number".equals(column.dataType())));
        assertTrue(view.columns().stream().anyMatch(column -> "campus_id".equals(column.columnName())));
        assertTrue(view.columns().stream().noneMatch(column -> "name".equals(column.columnName())));
    }

    @Test
    void saveValidBindingPersistsResourceAndBinding() {
        DataScopeConfigView view = service.save(100L, new DataScopeConfigSaveRequest(List.of(
            new DataScopeConfigSaveRequest.Binding("CAMPUS", "campus_id", "WITH_ALL_SENTINEL", 0L),
            new DataScopeConfigSaveRequest.Binding("ORG", "institution_id", "DIRECT", null))));

        assertTrue(view.configured());
        assertEquals(2, view.bindings().size());
        assertTrue(savedResource.get() != null);
        assertEquals("demo_table", savedResource.get().getResourceKey());
        assertEquals(2, savedBindings.size());
        assertEquals("WITH_ALL_SENTINEL", savedBindings.get(0).getMode());
        assertEquals(0L, savedBindings.get(0).getSentinelValue());
        verify(resourceMapper).insert(any(DataScopeResourceEntity.class));
    }

    @Test
    void saveRejectsEmptyBindings() {
        BusinessException ex = assertThrows(BusinessException.class,
            () -> service.save(100L, new DataScopeConfigSaveRequest(List.of())));
        assertTrue(ex.getMessage().contains("至少配置一个"));
        verify(resourceMapper, never()).insert(any(DataScopeResourceEntity.class));
    }

    @Test
    void saveRejectsNonNumericColumn() {
        BusinessException ex = assertThrows(BusinessException.class,
            () -> service.save(100L, request("CAMPUS", "name", "DIRECT", null)));
        assertTrue(ex.getMessage().contains("数字列"));
    }

    @Test
    void saveRejectsUnknownColumn() {
        BusinessException ex = assertThrows(BusinessException.class,
            () -> service.save(100L, request("CAMPUS", "nonexistent", "DIRECT", null)));
        assertTrue(ex.getMessage().contains("不存在该列"));
    }

    @Test
    void saveRejectsDimensionWithoutApplier() {
        BusinessException ex = assertThrows(BusinessException.class,
            () -> service.save(100L, request("DEPARTMENT", "campus_id", "DIRECT", null)));
        assertTrue(ex.getMessage().contains("不支持页面配置"));
    }

    @Test
    void saveRejectsModeNotSupportedByDimension() {
        BusinessException ex = assertThrows(BusinessException.class,
            () -> service.save(100L, request("ORG", "institution_id", "INCLUDING_NULL", null)));
        assertTrue(ex.getMessage().contains("不支持该收窄方式"));
    }

    @Test
    void saveRejectsDuplicateDimension() {
        DataScopeConfigSaveRequest request = new DataScopeConfigSaveRequest(List.of(
            new DataScopeConfigSaveRequest.Binding("CAMPUS", "campus_id", "DIRECT", null),
            new DataScopeConfigSaveRequest.Binding("CAMPUS", "institution_id", "DIRECT", null)));
        BusinessException ex = assertThrows(BusinessException.class,
            () -> service.save(100L, request));
        assertTrue(ex.getMessage().contains("同一维度只能配置一次"));
    }

    @Test
    void saveRejectsSentinelMissingValue() {
        BusinessException ex = assertThrows(BusinessException.class,
            () -> service.save(100L, request("CAMPUS", "campus_id", "WITH_ALL_SENTINEL", null)));
        assertTrue(ex.getMessage().contains("必须填写哨兵值"));
    }

    @Test
    void saveRejectsSentinelValueOnNonSentinelMode() {
        BusinessException ex = assertThrows(BusinessException.class,
            () -> service.save(100L, request("CAMPUS", "campus_id", "DIRECT", 1L)));
        assertTrue(ex.getMessage().contains("只有哨兵列模式"));
    }

    @Test
    void saveByKeyUpdatesBusinessResourceBindings() {
        when(dynamicTableMapper.selectOne(any())).thenReturn(null);
        when(dynamicSchemaService.columns("jp_campus")).thenReturn(schema().columns());
        DataScopeResourceEntity existing = new DataScopeResourceEntity();
        existing.setId(500L);
        existing.setResourceKey("jp_campus");
        existing.setLabel("校区");
        existing.setTableCode("");
        existing.setPhysicalTable("jp_campus");
        savedResource.set(existing);

        DataScopeConfigView view = service.saveByKey("jp_campus",
            request("ORG", "institution_id", "DIRECT", null));

        assertTrue(view.configured());
        assertEquals("jp_campus", view.resourceKey());
        assertEquals("校区", view.label());
        assertEquals(1, view.bindings().size());
        assertEquals("institution_id", savedBindings.get(0).getColumnName());
        verify(resourceMapper).updateById(existing);
    }

    @Test
    void listResourcesIncludesBusinessAndDynamicTables() {
        when(dynamicTableMapper.selectList(any())).thenReturn(List.of(table));
        DataScopeResourceEntity business = new DataScopeResourceEntity();
        business.setId(600L);
        business.setResourceKey("jp_campus");
        business.setLabel("校区");
        when(resourceMapper.selectList(any())).thenReturn(List.of(business));
        DataScopeResourceBindingEntity binding = new DataScopeResourceBindingEntity();
        binding.setResourceId(600L);
        binding.setDimensionKey("CAMPUS");
        binding.setColumnName("id");
        binding.setMode("DIRECT");
        binding.setSentinelValue(0L);
        when(bindingMapper.selectList(any())).thenReturn(List.of(binding));

        List<com.cornerstone.core.system.dto.DataScopeResourceSummaryView> resources =
            service.listResources();

        assertEquals(2, resources.size());
        assertEquals("jp_campus", resources.get(0).resourceKey());
        assertFalse(resources.get(0).dynamicTable());
        assertTrue(resources.get(0).configured());
        assertEquals(1, resources.get(0).effectiveBindings().size());
        assertEquals("demo_table", resources.get(1).resourceKey());
        assertTrue(resources.get(1).dynamicTable());
        assertFalse(resources.get(1).configured());
    }

    @Test
    void clearRejectsBusinessResource() {
        when(dynamicTableMapper.selectOne(any())).thenReturn(null);
        DataScopeResourceEntity business = new DataScopeResourceEntity();
        business.setId(600L);
        business.setResourceKey("jp_campus");
        savedResource.set(business);

        BusinessException ex = assertThrows(BusinessException.class,
            () -> service.clearByKey("jp_campus"));
        assertTrue(ex.getMessage().contains("不支持清除"));
        verify(bindingMapper, never()).physicalDeleteByResourceId(600L);
        verify(resourceMapper, never()).physicalDeleteById(600L);
    }

    @Test
    void clearPhysicallyDeletesBindingsAndResource() {
        DataScopeResourceEntity existing = new DataScopeResourceEntity();
        existing.setId(500L);
        existing.setResourceKey("demo_table");
        existing.setLabel("演示表");
        savedResource.set(existing);

        service.clear(100L);

        verify(bindingMapper).physicalDeleteByResourceId(500L);
        verify(resourceMapper).physicalDeleteById(500L);
    }

    private DataScopeConfigServiceImpl buildService(DataScopeResourceRegistry registry) {
        DataScopeApplier applier = new DataScopeApplier(registry, List.of(
            new OrgDataScopeDimensionApplier(),
            new CampusDataScopeDimensionApplier(),
            new ClassDataScopeDimensionApplier()));
        List<RoleDataScopeDimension> dimensions = new ArrayList<>();
        dimensions.add(dimension("ORG", "所属组织", 1));
        dimensions.add(dimension("DEPARTMENT", "所属部门", 2));
        dimensions.add(dimension("CAMPUS", "可访问校区", 3));
        dimensions.add(dimension("CLASS", "可访问班级", 4));
        return new DataScopeConfigServiceImpl(dynamicTableMapper, dynamicSchemaService,
            resourceMapper, bindingMapper, registry, applier, dimensions);
    }

    private static RoleDataScopeDimension dimension(String key, String label, int order) {
        RoleDataScopeDimension dimension = mock(RoleDataScopeDimension.class);
        when(dimension.dimensionKey()).thenReturn(key);
        when(dimension.dimensionLabel()).thenReturn(label);
        when(dimension.order()).thenReturn(order);
        return dimension;
    }

    private static DataScopeConfigSaveRequest request(String dimensionKey, String column,
                                                       String mode, Long sentinelValue) {
        return new DataScopeConfigSaveRequest(List.of(
            new DataScopeConfigSaveRequest.Binding(dimensionKey, column, mode, sentinelValue)));
    }

    private void authenticate() {
        AuthenticatedUser user = new AuthenticatedUser(1L, 5L, "operator",
            Set.of("PLATFORM_ADMIN"), Set.of(), Boolean.FALSE, "admin", null, null, null,
            Map.of());
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }

    private static DynamicSchema schema() {
        List<DynamicColumnView> columns = new ArrayList<>();
        for (String name : List.of("id", "status", "campus_id", "institution_id", "name",
            "created_at", "created_by", "updated_at", "updated_by",
            "enabled_at", "enabled_by", "disabled_at", "disabled_by",
            "deleted", "deleted_at", "deleted_by")) {
            String type = switch (name) {
                case "name", "status" -> "text";
                case "created_at", "updated_at", "enabled_at", "disabled_at", "deleted_at" -> "datetime";
                default -> "number";
            };
            columns.add(column(name, type));
        }
        return new DynamicSchema("demo_table", columns);
    }

    private static DynamicColumnView column(String name, String dataType) {
        return new DynamicColumnView(
            name, name, name, dataType, dataType, true, "id".equals(name), false, false,
            "text".equals(dataType) ? 64L : null, null, null, false, true, false, true, true, true);
    }
}
