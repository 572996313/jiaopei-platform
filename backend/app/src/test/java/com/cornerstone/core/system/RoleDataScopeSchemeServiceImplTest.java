package com.cornerstone.core.system;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.cornerstone.core.auth.domain.RoleDataScopeSchemeDimEntity;
import com.cornerstone.core.auth.domain.RoleDataScopeSchemeEntity;
import com.cornerstone.core.auth.domain.RoleEntity;
import com.cornerstone.core.auth.mapper.RoleDataScopeSchemeDimMapper;
import com.cornerstone.core.auth.mapper.RoleDataScopeSchemeMapper;
import com.cornerstone.core.auth.mapper.RoleMapper;
import com.cornerstone.core.auth.scope.RoleDataScopeDimension;
import com.cornerstone.core.auth.scope.RoleSchemeAssignment;
import com.cornerstone.core.auth.scope.RoleSchemeResolution;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.system.domain.SystemMenuEntity;
import com.cornerstone.core.system.domain.SystemRoleMenuEntity;
import com.cornerstone.core.system.mapper.SystemMenuMapper;
import com.cornerstone.core.system.service.impl.RoleDataScopeSchemeServiceImpl;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 方案解析口径：显式方案 > 端默认方案 > 无方案（不参与任何维度）；一个方案都没有时退回历史口径。
 */
class RoleDataScopeSchemeServiceImplTest {

    private final RoleDataScopeSchemeMapper schemeMapper = mock(RoleDataScopeSchemeMapper.class);
    private final RoleDataScopeSchemeDimMapper schemeDimMapper = mock(RoleDataScopeSchemeDimMapper.class);
    private final RoleMapper roleMapper = mock(RoleMapper.class);
    private final com.cornerstone.core.system.mapper.SystemRoleMenuMapper roleMenuMapper =
        mock(com.cornerstone.core.system.mapper.SystemRoleMenuMapper.class);
    private final SystemMenuMapper menuMapper = mock(SystemMenuMapper.class);
    private final Map<Long, List<String>> dimsByScheme = new LinkedHashMap<>();
    private final Map<Long, RoleEntity> rolesById = new LinkedHashMap<>();
    private RoleDataScopeSchemeServiceImpl service;

    @BeforeEach
    void setUp() {
        // LambdaQueryWrapper 触发 SQL 构建依赖 MyBatis-Plus 的实体元数据缓存，纯单测需手动初始化
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
            RoleDataScopeSchemeDimEntity.class);
        RoleDataScopeDimension org = dimension("ORG", "可访问组织");
        RoleDataScopeDimension department = dimension("DEPARTMENT", "可访问部门");
        service = new RoleDataScopeSchemeServiceImpl(
            schemeMapper, schemeDimMapper, roleMapper, roleMenuMapper, menuMapper,
            List.of(org, department));
        // 维度表按 schemeId 返回，模拟真实查询的 eq(scheme_id)
        when(schemeDimMapper.selectList(any(LambdaQueryWrapper.class))).thenAnswer(invocation -> {
            LambdaQueryWrapper<?> wrapper = invocation.getArgument(0);
            // 3.5.x 的参数是惰性求值的，先触发 SQL 片段构建才会填充参数表
            wrapper.getSqlSegment();
            Collection<Object> values = wrapper.getParamNameValuePairs().values();
            Long schemeId = values.stream()
                .filter(Long.class::isInstance)
                .map(Long.class::cast)
                .findFirst()
                .orElse(null);
            return dimsByScheme.getOrDefault(schemeId, List.of()).stream()
                .map(key -> dim(schemeId, key))
                .toList();
        });
        when(roleMapper.selectBatchIds(any())).thenAnswer(invocation -> {
            Collection<Long> ids = invocation.getArgument(0);
            return ids.stream().map(rolesById::get).filter(java.util.Objects::nonNull).toList();
        });
        when(roleMapper.selectById(any())).thenAnswer(invocation ->
            rolesById.get(invocation.getArgument(0)));
        // 角色未挂菜单时按管理后台推断端，同步返回空列表避免 NPE
        when(roleMenuMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of());
    }

    @Test
    void noSchemesAtAllKeepsLegacyBehaviour() {
        when(schemeMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of());

        RoleSchemeAssignment assignment = service.resolveForRoles(List.of(1L, 2L), "parent");
        assertTrue(assignment.legacyAll());
        assertEquals(Set.of(1L, 2L), assignment.participatingRoles("ORG", List.of(1L, 2L)));
        assertTrue(service.resolveForRole(1L).legacyAll());
    }

    @Test
    void explicitRoleSchemeWinsOverPortalDefault() {
        schemes(scheme(1L, "ADMIN_DEFAULT", "admin", true), scheme(2L, "MINIAPP_BINDING", null, true));
        dims(1L, "ORG", "DEPARTMENT");
        dims(2L);
        role(1L, "MINIAPP_BINDING");
        role(2L, null);

        RoleSchemeAssignment assignment = service.resolveForRoles(List.of(1L, 2L), "admin");

        // 角色1显式挂小程序方案 → 不参与任何维度；角色2跟随管理后台默认方案 → 全部维度
        assertEquals(Set.of(), assignment.participatingRoles("ORG", List.of(1L)));
        assertEquals(Set.of(2L), assignment.participatingRoles("ORG", List.of(1L, 2L)));
        assertEquals(Set.of(2L), assignment.participatingRoles("DEPARTMENT", List.of(1L, 2L)));
    }

    @Test
    void nullPortalDefaultCoversOtherPortals() {
        schemes(scheme(1L, "ADMIN_DEFAULT", "admin", true), scheme(2L, "MINIAPP_BINDING", null, true));
        dims(1L, "ORG", "DEPARTMENT");
        dims(2L);
        role(1L, null);

        RoleSchemeAssignment assignment = service.resolveForRoles(List.of(1L), "parent");

        // 家长/学生端没有专属默认方案，落到 applies_portal 为空的兜底方案 → 不参与维度
        assertEquals(Set.of(), assignment.participatingRoles("ORG", List.of(1L)));
    }

    @Test
    void roleWithBusinessPortalMenuUsesThatPortalDefault() {
        // 业务角色通常同时挂着管理后台页面和业务端入口：判断端时不能被管理后台菜单带偏
        schemes(scheme(1L, "ADMIN_DEFAULT", "admin", true), scheme(2L, "MINIAPP_BINDING", null, true));
        dims(1L, "ORG", "DEPARTMENT");
        dims(2L);
        role(1L, null);
        when(roleMenuMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(
            roleMenu(10L), roleMenu(20L)));
        when(menuMapper.selectBatchIds(any())).thenReturn(List.of(
            menu(10L, "admin"), menu(20L, "parent")));

        RoleSchemeResolution resolution = service.resolveForRole(1L);

        assertEquals("MINIAPP_BINDING", resolution.schemeCode());
        assertTrue(resolution.inherited());
        assertFalse(resolution.applies("ORG"));
    }

    @Test
    void disabledSchemesFailClosedInsteadOfFallingBackToLegacy() {
        // 有方案但全被停用 ≠ 未迁移部署：不能让停用操作把所有端重新放成「参与全部维度」
        RoleDataScopeSchemeEntity disabled = scheme(1L, "ADMIN_DEFAULT", "admin", true);
        disabled.setStatus("disabled");
        schemes(disabled);
        role(1L, null);

        RoleSchemeAssignment assignment = service.resolveForRoles(List.of(1L), "admin");

        assertFalse(assignment.legacyAll());
        assertEquals(Set.of(), assignment.participatingRoles("ORG", List.of(1L)));
    }

    @Test
    void roleWithoutAnyDefaultSchemeParticipatesInNoDimension() {
        schemes(scheme(1L, "ADMIN_DEFAULT", "admin", true));
        dims(1L, "ORG");
        role(1L, null);

        RoleSchemeAssignment assignment = service.resolveForRoles(List.of(1L), "parent");

        assertFalse(assignment.legacyAll());
        assertEquals(Set.of(), assignment.participatingRoles("ORG", List.of(1L)));
    }

    @Test
    void inactiveOrMissingSchemeFallsBackToPortalDefault() {
        // 停用/删除的方案已由 SQL 过滤掉，角色仍挂着旧编码时按端默认方案生效
        schemes(scheme(1L, "ADMIN_DEFAULT", "admin", true));
        dims(1L, "ORG", "DEPARTMENT");
        role(1L, "MINIAPP_BINDING");

        RoleSchemeResolution resolution = service.resolveForRole(1L);

        assertEquals("ADMIN_DEFAULT", resolution.schemeCode());
        assertTrue(resolution.inherited());
        assertTrue(resolution.applies("ORG"));
    }

    @Test
    void explicitSchemeResolutionIsNotInherited() {
        schemes(scheme(1L, "ADMIN_DEFAULT", "admin", true), scheme(2L, "ORG_ONLY", "admin", false));
        dims(1L, "ORG", "DEPARTMENT");
        dims(2L, "ORG");
        role(1L, "ORG_ONLY");

        RoleSchemeResolution resolution = service.resolveForRole(1L);

        assertEquals("ORG_ONLY", resolution.schemeCode());
        assertFalse(resolution.inherited());
        assertTrue(resolution.applies("ORG"));
        assertFalse(resolution.applies("DEPARTMENT"));
    }

    @Test
    void unknownPreviewSchemeIsRejected() {
        schemes(scheme(1L, "ADMIN_DEFAULT", "admin", true));
        dims(1L, "ORG");

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service.describe("NOT_EXISTS", 1L));

        assertEquals(ResultCode.BAD_REQUEST, exception.getResultCode());
    }

    private void schemes(RoleDataScopeSchemeEntity... entities) {
        when(schemeMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(entities));
    }

    private void dims(Long schemeId, String... keys) {
        dimsByScheme.put(schemeId, List.of(keys));
    }

    private void role(Long roleId, String schemeCode) {
        RoleEntity role = new RoleEntity();
        role.setId(roleId);
        role.setDataScopeScheme(schemeCode);
        rolesById.put(roleId, role);
    }

    private static RoleDataScopeSchemeEntity scheme(Long id, String code, String portal, boolean isDefault) {
        RoleDataScopeSchemeEntity entity = new RoleDataScopeSchemeEntity();
        entity.setId(id);
        entity.setSchemeCode(code);
        entity.setSchemeName(code);
        entity.setAppliesPortal(portal);
        entity.setIsDefault(isDefault);
        entity.setStatus("active");
        entity.setSortOrder(10);
        return entity;
    }

    private static RoleDataScopeSchemeDimEntity dim(Long schemeId, String key) {
        RoleDataScopeSchemeDimEntity entity = new RoleDataScopeSchemeDimEntity();
        entity.setSchemeId(schemeId);
        entity.setDimensionKey(key);
        return entity;
    }

    private static SystemRoleMenuEntity roleMenu(Long menuId) {
        SystemRoleMenuEntity entity = new SystemRoleMenuEntity();
        entity.setRoleId(1L);
        entity.setMenuId(menuId);
        return entity;
    }

    private static SystemMenuEntity menu(Long id, String portal) {
        SystemMenuEntity entity = new SystemMenuEntity();
        entity.setId(id);
        entity.setPortal(portal);
        return entity;
    }

    private static RoleDataScopeDimension dimension(String key, String label) {
        RoleDataScopeDimension dimension = mock(RoleDataScopeDimension.class);
        when(dimension.dimensionKey()).thenReturn(key);
        when(dimension.dimensionLabel()).thenReturn(label);
        return dimension;
    }
}
