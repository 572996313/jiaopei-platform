package com.cornerstone.core.system;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.auth.domain.RoleEntity;
import com.cornerstone.core.auth.domain.UserAccountEntity;
import com.cornerstone.core.auth.domain.UserRoleRelEntity;
import com.cornerstone.core.auth.mapper.RoleDataScopeMapper;
import com.cornerstone.core.auth.mapper.RoleMapper;
import com.cornerstone.core.auth.mapper.UserAccountMapper;
import com.cornerstone.core.auth.mapper.UserRoleRelMapper;
import com.cornerstone.core.auth.scope.DataScopeAssignment;
import com.cornerstone.core.auth.scope.DataScopeBinding;
import com.cornerstone.core.auth.scope.DataScopeColumnMode;
import com.cornerstone.core.auth.scope.DataScopeEndpointCatalog;
import com.cornerstone.core.auth.scope.DataScopeEndpointDescriptor;
import com.cornerstone.core.auth.scope.DataScopeLevel;
import com.cornerstone.core.auth.scope.DataScopeMode;
import com.cornerstone.core.auth.scope.DataScopeResource;
import com.cornerstone.core.auth.scope.DataScopeResourceRegistry;
import com.cornerstone.core.auth.scope.DataScopeSnapshotResolver;
import com.cornerstone.core.auth.scope.DataScopeSnapshotResolver.DimensionResolution;
import com.cornerstone.core.auth.scope.ResolvedDataScope;
import com.cornerstone.core.auth.scope.RoleDataScopeDimension;
import com.cornerstone.core.auth.scope.RoleDataScopeLevel;
import com.cornerstone.core.auth.scope.RoleDataScopeOption;
import com.cornerstone.core.auth.security.UserAccessTokenService;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.system.domain.SystemFeatureApiEntity;
import com.cornerstone.core.system.domain.entity.ListConfigEntity;
import com.cornerstone.core.system.domain.SystemFeatureEntity;
import com.cornerstone.core.system.domain.SystemMenuEntity;
import com.cornerstone.core.system.domain.SystemRoleMenuEntity;
import com.cornerstone.core.system.feature.FeatureEndpointCatalog;
import com.cornerstone.core.system.feature.FeatureEndpointDescriptor;
import com.cornerstone.core.system.feature.FeatureGrantService;
import com.cornerstone.core.system.feature.FeatureGrantService.RoleFeatureSnapshot;
import com.cornerstone.core.system.insight.DataScopeInsight;
import com.cornerstone.core.system.insight.PageGuardCatalogContributor;
import com.cornerstone.core.system.insight.PageGuardEntry;
import com.cornerstone.core.system.insight.PageRowCounter;
import com.cornerstone.core.system.mapper.ListConfigMapper;
import com.cornerstone.core.system.mapper.SystemFeatureApiMapper;
import com.cornerstone.core.system.mapper.SystemFeatureMapper;
import com.cornerstone.core.system.mapper.SystemMenuMapper;
import com.cornerstone.core.system.mapper.SystemRoleMenuMapper;
import com.cornerstone.core.system.service.impl.PermissionInsightServiceImpl;
import com.cornerstone.core.tenant.domain.InstitutionEntity;
import com.cornerstone.core.tenant.mapper.InstitutionMapper;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PermissionInsightServiceImplTest {

    private static final Long ORG_ID = 7L;
    private static final Long PAGE_ID = 55L;

    private final SystemMenuMapper menuMapper = mock(SystemMenuMapper.class);
    private final SystemRoleMenuMapper roleMenuMapper = mock(SystemRoleMenuMapper.class);
    private final SystemFeatureMapper featureMapper = mock(SystemFeatureMapper.class);
    private final SystemFeatureApiMapper featureApiMapper = mock(SystemFeatureApiMapper.class);
    private final RoleMapper roleMapper = mock(RoleMapper.class);
    private final UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
    private final UserRoleRelMapper userRoleRelMapper = mock(UserRoleRelMapper.class);
    private final RoleDataScopeMapper roleDataScopeMapper = mock(RoleDataScopeMapper.class);
    private final InstitutionMapper institutionMapper = mock(InstitutionMapper.class);
    private final FeatureGrantService featureGrantService = mock(FeatureGrantService.class);
    private final UserAccessTokenService userAccessTokenService = mock(UserAccessTokenService.class);
    private final DataScopeSnapshotResolver snapshotResolver = mock(DataScopeSnapshotResolver.class);
    private final FeatureEndpointCatalog endpointCatalog = mock(FeatureEndpointCatalog.class);
    private final DataScopeEndpointCatalog dataScopeEndpointCatalog = mock(DataScopeEndpointCatalog.class);
    private final ListConfigMapper listConfigMapper = mock(ListConfigMapper.class);
    private final DataScopeResourceRegistry dataScopeResourceRegistry = mock(DataScopeResourceRegistry.class);
    private final RoleDataScopeDimension classDimension = classDimension();
    private final PageRowCounter counter = mock(PageRowCounter.class);

    private final PermissionInsightServiceImpl service = new PermissionInsightServiceImpl(
        menuMapper, roleMenuMapper, featureMapper, featureApiMapper, roleMapper, userAccountMapper,
        userRoleRelMapper, roleDataScopeMapper, institutionMapper, featureGrantService,
        userAccessTokenService, snapshotResolver,
        List.of(classDimension),
        List.of((PageGuardCatalogContributor) () -> List.of(new PageGuardEntry(
            "education_students", Set.of("CLASS"), "经名册收窄"))),
        List.of(counter),
        endpointCatalog,
        dataScopeEndpointCatalog,
        listConfigMapper,
        dataScopeResourceRegistry);

    @BeforeAll
    static void initEntityTableInfo() {
        // 单测环境没有 MyBatis 启动流程，手动注册实体元数据，wrapper 的 lambda 才能解析出列名
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, ListConfigEntity.class);
    }

    @BeforeEach
    void stubListConfigs() {
        when(listConfigMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of());
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void profileRequiresInsightReader() {
        authenticate("ORG_STAFF", Set.of("attendance-save"));

        BusinessException error = assertThrows(BusinessException.class, () -> service.profile());
        assertTrue(error.getMessage().contains("权限洞察"));
    }

    @Test
    void explainAlsoRequiresInsightReader() {
        authenticate("ORG_STAFF", Set.of("attendance-save"));

        assertThrows(BusinessException.class, () -> service.explain(9L, "education_students"));
    }

    @Test
    void roleAssignerMayReadProfile() {
        authenticate("ORG_STAFF", Set.of("role-assign-menus"));
        stubMenus();
        when(roleMapper.selectList(any())).thenReturn(List.of());
        when(roleMenuMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of());
        // 实现会对功能列表原地排序，夹具必须给可变列表（与 MyBatis-Plus 实际返回一致）
        when(featureMapper.selectList(any(LambdaQueryWrapper.class)))
            .thenReturn(new ArrayList<>());
        when(featureApiMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of());
        when(roleDataScopeMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of());
        when(endpointCatalog.list()).thenReturn(List.of());
        when(dataScopeEndpointCatalog.list()).thenReturn(List.of());

        var profile = service.profile();

        assertEquals(1, profile.pages().size());
        assertTrue(profile.pages().get(0).guardRegistered());
        assertEquals(List.of("CLASS"), profile.pages().get(0).dimensionKeys());
    }

    @Test
    void unboundReadApisAreCountedButWritesAreNot() {
        authenticateAsPlatformAdmin();
        stubMenus();
        when(roleMapper.selectList(any())).thenReturn(List.of());
        when(roleMenuMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of());
        // 实现会对功能列表原地排序，夹具必须给可变列表（与 MyBatis-Plus 实际返回一致）
        when(featureMapper.selectList(any(LambdaQueryWrapper.class)))
            .thenReturn(new ArrayList<>());
        when(featureApiMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of());
        when(roleDataScopeMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of());
        when(dataScopeEndpointCatalog.list()).thenReturn(List.of());
        when(endpointCatalog.list()).thenReturn(List.of(
            descriptor("GET", "/education/students/page", false),
            descriptor("POST", "/education/students", true)));

        var profile = service.profile();

        assertEquals(1, profile.unboundReadApiCount());
        assertEquals("/education/students/page", profile.unboundReadApis().get(0).path());
    }

    @Test
    void explainReportsEntryFeaturesAndDimensionValues() {
        authenticateAsPlatformAdmin();
        stubMenus();
        stubTargetUser(List.of(100L));
        when(roleMapper.selectList(any())).thenReturn(List.of(
            role(100L, "班主任"),
            role(101L, "配了白名单的角色")));
        when(roleMenuMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(
            menuRel(100L, PAGE_ID)));
        when(institutionMapper.selectById(ORG_ID)).thenReturn(institution());
        when(userAccessTokenService.resolvePortal(any(), any())).thenReturn("admin");
        when(featureGrantService.loadForRoles(anyList())).thenReturn(
            new RoleFeatureSnapshot(Set.of(500L), Set.of()));
        when(featureMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(new ArrayList<>(
            List.of(feature(500L, "新增学员"), feature(501L, "删除学员"))));
        // 角色 100 配了班级白名单 {101}；角色 101 也参与但没配置 → 整体被放大成不限制
        Map<Long, ResolvedDataScope> perRole = new java.util.LinkedHashMap<>();
        perRole.put(100L, new ResolvedDataScope("CLASS", DataScopeLevel.CUSTOM, true, Set.of(101L)));
        perRole.put(101L, null);
        when(snapshotResolver.resolveDetailed(any(), any(), any())).thenReturn(List.of(
            new DimensionResolution("CLASS", Set.of(100L, 101L), perRole, null, null)));
        when(counter.menuCode()).thenReturn("education_students");
        when(counter.rowLabel()).thenReturn("名学员");
        when(counter.count(any(DataScopeInsight.class))).thenReturn(null);

        var explain = service.explain(9L, "education_students");

        assertFalse(explain.platformAdmin());
        assertTrue(explain.entry().accessible());
        assertEquals(List.of("班主任"), explain.entry().grantedByRoleNames());
        assertEquals(2, explain.features().size());
        assertTrue(explain.features().get(0).granted());
        assertFalse(explain.features().get(1).granted());
        assertEquals(1, explain.dimensions().size());
        var dimension = explain.dimensions().get(0);
        assertTrue(dimension.declared());
        assertFalse(dimension.restricted());
        assertEquals(List.of("配了白名单的角色"), dimension.unconfiguredRoleNames());
        assertTrue(explain.warnings().stream().anyMatch(warning -> warning.contains("放大成不限制")));
        verify(snapshotResolver).resolveDetailed(any(), any(), any());
    }

    @Test
    void explainShowsExpandedValuesAndCountForRestrictedUser() {
        authenticateAsPlatformAdmin();
        stubMenus();
        stubTargetUser(List.of(100L));
        when(roleMapper.selectList(any())).thenReturn(List.of(role(100L, "班主任")));
        when(roleMenuMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(
            menuRel(100L, PAGE_ID)));
        when(institutionMapper.selectById(ORG_ID)).thenReturn(institution());
        when(userAccessTokenService.resolvePortal(any(), any())).thenReturn("admin");
        when(featureGrantService.loadForRoles(anyList())).thenReturn(
            new RoleFeatureSnapshot(Set.of(), Set.of()));
        // 实现会对功能列表原地排序，夹具必须给可变列表（与 MyBatis-Plus 实际返回一致）
        when(featureMapper.selectList(any(LambdaQueryWrapper.class)))
            .thenReturn(new ArrayList<>());
        when(snapshotResolver.resolveDetailed(any(), any(), any())).thenReturn(List.of(
            new DimensionResolution("CLASS", Set.of(100L),
                Map.of(100L, new ResolvedDataScope("CLASS", DataScopeLevel.RELATED, true, Set.of())),
                new ResolvedDataScope("CLASS", DataScopeLevel.RELATED, true, Set.of()),
                new DataScopeAssignment(DataScopeLevel.CUSTOM,
                    // LinkedHashSet 保证迭代顺序，断言才稳定
                    new LinkedHashSet<>(List.of(101L, 999L))))));
        when(counter.menuCode()).thenReturn("education_students");
        when(counter.rowLabel()).thenReturn("名学员");
        when(counter.count(any(DataScopeInsight.class))).thenReturn(2L);

        var explain = service.explain(9L, "education_students");

        var dimension = explain.dimensions().get(0);
        assertTrue(dimension.restricted());
        // 生效档位取合并结果的 RELATED，最终白名单是展开后的 CUSTOM
        assertEquals("本人任教班级", dimension.levelLabel());
        assertTrue(dimension.dynamicRelated());
        // 999 不在维度选项里，退化为直接显示 ID；values 集合不保序，按 ID 排序后再断言
        assertEquals(List.of("一班", "999"),
            dimension.values().stream()
                .sorted(java.util.Comparator.comparing(item -> item.value()))
                .map(item -> item.name())
                .toList());
        assertEquals(2L, dimension.visibleRowCount());
        assertEquals("名学员", dimension.rowLabel());
    }

    @Test
    void platformAdminTargetBypassesAllScopes() {
        authenticateAsPlatformAdmin();
        stubMenus();
        stubTargetUser(List.of(1L));
        when(roleMapper.selectList(any())).thenReturn(List.of(
            role(1L, "PLATFORM_ADMIN", "平台管理员")));
        when(roleMenuMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of());
        when(institutionMapper.selectById(ORG_ID)).thenReturn(institution());
        when(userAccessTokenService.resolvePortal(any(), any())).thenReturn("admin");
        when(featureGrantService.loadForRoles(anyList())).thenReturn(
            new RoleFeatureSnapshot(Set.of(), Set.of()));
        // 实现会对功能列表原地排序，夹具必须给可变列表（与 MyBatis-Plus 实际返回一致）
        when(featureMapper.selectList(any(LambdaQueryWrapper.class)))
            .thenReturn(new ArrayList<>());

        var explain = service.explain(9L, "education_students");

        assertTrue(explain.platformAdmin());
        assertTrue(explain.entry().accessible());
        verify(snapshotResolver, never()).resolveDetailed(any(), any(), any());
        assertTrue(explain.warnings().stream().anyMatch(warning -> warning.contains("平台管理员")));
    }

    @Test
    void profileShowsPageDataScopeResourcesFromAnnotatedEndpoints() {
        authenticateAsPlatformAdmin();
        stubMenus();
        when(roleMapper.selectList(any())).thenReturn(List.of());
        when(roleMenuMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of());
        when(featureMapper.selectList(any(LambdaQueryWrapper.class)))
            .thenReturn(new ArrayList<>(List.of(feature(500L, "查看校区"))));
        SystemFeatureApiEntity api = new SystemFeatureApiEntity();
        api.setFeatureId(500L);
        api.setHandlerKey("com.example.CampusController#list()");
        when(featureApiMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(api));
        when(roleDataScopeMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of());
        when(endpointCatalog.list()).thenReturn(List.of());
        when(dataScopeEndpointCatalog.list()).thenReturn(List.of(new DataScopeEndpointDescriptor(
            api.getHandlerKey(),
            DataScopeMode.AUTO,
            List.of(new DataScopeResource("jp_campus", "校区", List.of(
                new DataScopeBinding("CAMPUS", "id", DataScopeColumnMode.DIRECT),
                new DataScopeBinding("ORG", "institution_id", DataScopeColumnMode.DIRECT)))))));

        var profile = service.profile();

        var resources = profile.pages().get(0).dataScopeResources();
        assertEquals(1, resources.size());
        assertEquals("jp_campus", resources.get(0).resourceKey());
        assertEquals(List.of("AUTO"), resources.get(0).modes());
        assertEquals(List.of("id", "institution_id"),
            resources.get(0).bindings().stream().map(binding -> binding.column()).toList());
    }

    @Test
    void explainRejectsUnknownMenuCode() {
        authenticateAsPlatformAdmin();
        when(menuMapper.selectOne(any(LambdaQueryWrapper.class))).thenReturn(null);

        assertThrows(BusinessException.class, () -> service.explain(9L, "not_a_page"));
    }

    // ---- 夹具 ----

    private void stubMenus() {
        SystemMenuEntity catalog = new SystemMenuEntity();
        catalog.setId(12L);
        catalog.setMenuCode("system_org_permission");
        catalog.setMenuName("机构与权限");
        catalog.setMenuType("catalog");
        SystemMenuEntity page = new SystemMenuEntity();
        page.setId(PAGE_ID);
        page.setParentId(12L);
        page.setPortal("admin");
        page.setMenuCode("education_students");
        page.setMenuName("学员档案");
        page.setMenuType("menu");
        page.setPath("/students");
        page.setVisible(true);
        page.setStatus("active");
        when(menuMapper.selectList(any(LambdaQueryWrapper.class)))
            .thenReturn(List.of(catalog, page));
        when(menuMapper.selectOne(any(LambdaQueryWrapper.class))).thenReturn(page);
    }

    private void stubTargetUser(List<Long> roleIds) {
        UserAccountEntity user = new UserAccountEntity();
        user.setId(9L);
        user.setUsername("teacher01");
        user.setDisplayName("张老师");
        user.setInstitutionId(ORG_ID);
        when(userAccountMapper.selectById(9L)).thenReturn(user);
        when(userRoleRelMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(
            roleIds.stream().map(this::rel).toList());
    }

    private SystemRoleMenuEntity menuRel(Long roleId, Long menuId) {
        SystemRoleMenuEntity entity = new SystemRoleMenuEntity();
        entity.setRoleId(roleId);
        entity.setMenuId(menuId);
        entity.setDeleted(false);
        return entity;
    }

    private UserRoleRelEntity rel(Long roleId) {
        UserRoleRelEntity entity = new UserRoleRelEntity();
        entity.setUserId(9L);
        entity.setRoleId(roleId);
        return entity;
    }

    private RoleEntity role(Long id, String name) {
        return role(id, "ROLE_" + id, name);
    }

    private RoleEntity role(Long id, String code, String name) {
        RoleEntity role = new RoleEntity();
        role.setId(id);
        role.setRoleCode(code);
        role.setRoleName(name);
        role.setStatus("active");
        return role;
    }

    private SystemFeatureEntity feature(Long id, String name) {
        SystemFeatureEntity feature = new SystemFeatureEntity();
        feature.setId(id);
        feature.setPageMenuId(PAGE_ID);
        feature.setFeatureKey("key-" + id);
        feature.setFeatureName(name);
        feature.setStatus("active");
        feature.setDeleted(false);
        return feature;
    }

    private InstitutionEntity institution() {
        InstitutionEntity institution = new InstitutionEntity();
        institution.setId(ORG_ID);
        institution.setOrgName("总店");
        return institution;
    }

    private static RoleDataScopeDimension classDimension() {
        RoleDataScopeDimension dimension = mock(RoleDataScopeDimension.class);
        when(dimension.dimensionKey()).thenReturn("CLASS");
        when(dimension.dimensionLabel()).thenReturn("可访问班级");
        when(dimension.order()).thenReturn(40);
        when(dimension.levels()).thenReturn(List.of(
            new RoleDataScopeLevel("ALL", "全部班级", false),
            new RoleDataScopeLevel("RELATED", "本人任教班级", false),
            new RoleDataScopeLevel("CUSTOM", "指定班级", true)));
        when(dimension.options(any())).thenReturn(List.of(
            new RoleDataScopeOption(101L, "C1", "一班", "active", true),
            new RoleDataScopeOption(102L, "C2", "二班", "active", true)));
        return dimension;
    }

    private static FeatureEndpointDescriptor descriptor(String method, String path, boolean write) {
        return new FeatureEndpointDescriptor("k#" + path, method, path, "说明", "控制器", "c.C",
            "模块", write, List.of());
    }

    private void authenticate(String roleCode, Set<String> featureKeys) {
        AuthenticatedUser user = new AuthenticatedUser(1L, ORG_ID, "viewer", Set.of(roleCode),
            false, "admin", null, null, null, null, Set.of(), featureKeys);
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(user, "token", Set.of()));
    }

    private void authenticateAsPlatformAdmin() {
        authenticate("PLATFORM_ADMIN", Set.of());
    }
}
