package com.cornerstone.core.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.auth.context.AuthContext;
import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.auth.domain.RoleDataScopeEntity;
import com.cornerstone.core.auth.domain.RoleEntity;
import com.cornerstone.core.auth.domain.UserAccountEntity;
import com.cornerstone.core.auth.domain.UserRoleRelEntity;
import com.cornerstone.core.auth.mapper.RoleDataScopeMapper;
import com.cornerstone.core.auth.mapper.RoleMapper;
import com.cornerstone.core.auth.mapper.UserAccountMapper;
import com.cornerstone.core.auth.mapper.UserRoleRelMapper;
import com.cornerstone.core.auth.scope.DataScopeAssignment;
import com.cornerstone.core.auth.scope.DataScopeColumnMode;
import com.cornerstone.core.auth.scope.DataScopeContext;
import com.cornerstone.core.auth.scope.DataScopeEndpointCatalog;
import com.cornerstone.core.auth.scope.DataScopeEndpointDescriptor;
import com.cornerstone.core.auth.scope.DataScopeLevel;
import com.cornerstone.core.auth.scope.DataScopeResource;
import com.cornerstone.core.auth.scope.DataScopeResourceRegistry;
import com.cornerstone.core.auth.scope.DataScopeSnapshotResolver;
import com.cornerstone.core.auth.scope.DataScopeSnapshotResolver.DimensionResolution;
import com.cornerstone.core.auth.scope.ResolvedDataScope;
import com.cornerstone.core.auth.scope.RoleDataScopeDimension;
import com.cornerstone.core.auth.scope.RoleDataScopeLevel;
import com.cornerstone.core.auth.scope.RoleDataScopeOption;
import com.cornerstone.core.auth.security.UserAccessTokenService;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.status.CommonStatus;
import com.cornerstone.core.system.domain.SystemFeatureApiEntity;
import com.cornerstone.core.system.domain.SystemFeatureEntity;
import com.cornerstone.core.system.domain.SystemMenuEntity;
import com.cornerstone.core.system.domain.SystemRoleMenuEntity;
import com.cornerstone.core.system.domain.entity.ListConfigEntity;
import com.cornerstone.core.system.dto.PermissionInsightViews.DataScopeBindingView;
import com.cornerstone.core.system.dto.PermissionInsightViews.DimensionConfigSummary;
import com.cornerstone.core.system.dto.PermissionInsightViews.ExplainDimensionView;
import com.cornerstone.core.system.dto.PermissionInsightViews.ExplainEntryView;
import com.cornerstone.core.system.dto.PermissionInsightViews.ExplainFeatureView;
import com.cornerstone.core.system.dto.PermissionInsightViews.ExplainPageView;
import com.cornerstone.core.system.dto.PermissionInsightViews.ExplainUserView;
import com.cornerstone.core.system.dto.PermissionInsightViews.ExplainValueView;
import com.cornerstone.core.system.dto.PermissionInsightViews.PageDataScopeResourceView;
import com.cornerstone.core.system.dto.PermissionInsightViews.PageFeatureView;
import com.cornerstone.core.system.dto.PermissionInsightViews.PageProfileView;
import com.cornerstone.core.system.dto.PermissionInsightViews.PermissionExplainView;
import com.cornerstone.core.system.dto.PermissionInsightViews.PermissionProfileView;
import com.cornerstone.core.system.dto.PermissionInsightViews.RoleDimensionLevel;
import com.cornerstone.core.system.dto.PermissionInsightViews.UnboundApiView;
import com.cornerstone.core.system.feature.FeatureEndpointCatalog;
import com.cornerstone.core.system.feature.FeatureEndpointDescriptor;
import com.cornerstone.core.system.feature.FeatureGrantService;
import com.cornerstone.core.system.insight.DataScopeInsight;
import com.cornerstone.core.system.insight.PageGuardCatalogContributor;
import com.cornerstone.core.system.insight.PageGuardEntry;
import com.cornerstone.core.system.insight.PageRowCounter;
import com.cornerstone.core.system.mapper.ListConfigMapper;
import com.cornerstone.core.system.mapper.SystemFeatureApiMapper;
import com.cornerstone.core.system.mapper.SystemFeatureMapper;
import com.cornerstone.core.system.mapper.SystemMenuMapper;
import com.cornerstone.core.system.mapper.SystemRoleMenuMapper;
import com.cornerstone.core.system.service.PermissionInsightService;
import com.cornerstone.core.tenant.domain.InstitutionEntity;
import com.cornerstone.core.tenant.mapper.InstitutionMapper;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.springframework.stereotype.Service;

/**
 * 权限洞察实现：三层权限（页面入口 / 页面功能 / 数据范围守卫）在一处摊开。
 *
 * <p>访问门槛：平台管理员，或持有「授权页面与功能」（{@code role-assign-menus}）功能的账号——
 * 能管角色的人才能看权限洞察。解释器对目标账号按登录快照同口径离线解析，
 * 平台管理员目标账号直接短路为「全部不限制」。</p>
 */
@Service("permissionInsightService")
public class PermissionInsightServiceImpl implements PermissionInsightService {

    private static final String PLATFORM_ADMIN_ROLE = "PLATFORM_ADMIN";
    private static final String ROLE_ASSIGN_FEATURE_KEY = "role-assign-menus";
    private static final String PORTAL_ADMIN = "admin";
    private static final String MENU_TYPE_MENU = "menu";
    private static final String MENU_TYPE_CATALOG = "catalog";
    /** 未绑定读接口清单的展示上限；超出部分只报总数。 */
    private static final int UNBOUND_API_LIMIT = 200;

    private final SystemMenuMapper menuMapper;
    private final SystemRoleMenuMapper roleMenuMapper;
    private final SystemFeatureMapper featureMapper;
    private final SystemFeatureApiMapper featureApiMapper;
    private final RoleMapper roleMapper;
    private final UserAccountMapper userAccountMapper;
    private final UserRoleRelMapper userRoleRelMapper;
    private final RoleDataScopeMapper roleDataScopeMapper;
    private final InstitutionMapper institutionMapper;
    private final FeatureGrantService featureGrantService;
    private final UserAccessTokenService userAccessTokenService;
    private final DataScopeSnapshotResolver dataScopeSnapshotResolver;
    private final List<RoleDataScopeDimension> dimensions;
    private final List<PageGuardCatalogContributor> guardContributors;
    private final List<PageRowCounter> rowCounters;
    private final FeatureEndpointCatalog endpointCatalog;
    private final DataScopeEndpointCatalog dataScopeEndpointCatalog;
    private final ListConfigMapper listConfigMapper;
    private final DataScopeResourceRegistry dataScopeResourceRegistry;

    public PermissionInsightServiceImpl(SystemMenuMapper menuMapper,
                                        SystemRoleMenuMapper roleMenuMapper,
                                        SystemFeatureMapper featureMapper,
                                        SystemFeatureApiMapper featureApiMapper,
                                        RoleMapper roleMapper,
                                        UserAccountMapper userAccountMapper,
                                        UserRoleRelMapper userRoleRelMapper,
                                        RoleDataScopeMapper roleDataScopeMapper,
                                        InstitutionMapper institutionMapper,
                                        FeatureGrantService featureGrantService,
                                        UserAccessTokenService userAccessTokenService,
                                        DataScopeSnapshotResolver dataScopeSnapshotResolver,
                                        List<RoleDataScopeDimension> dimensions,
                                        List<PageGuardCatalogContributor> guardContributors,
                                        List<PageRowCounter> rowCounters,
                                        FeatureEndpointCatalog endpointCatalog,
                                        DataScopeEndpointCatalog dataScopeEndpointCatalog,
                                        ListConfigMapper listConfigMapper,
                                        DataScopeResourceRegistry dataScopeResourceRegistry) {
        this.menuMapper = menuMapper;
        this.roleMenuMapper = roleMenuMapper;
        this.featureMapper = featureMapper;
        this.featureApiMapper = featureApiMapper;
        this.roleMapper = roleMapper;
        this.userAccountMapper = userAccountMapper;
        this.userRoleRelMapper = userRoleRelMapper;
        this.roleDataScopeMapper = roleDataScopeMapper;
        this.institutionMapper = institutionMapper;
        this.featureGrantService = featureGrantService;
        this.userAccessTokenService = userAccessTokenService;
        this.dataScopeSnapshotResolver = dataScopeSnapshotResolver;
        this.dimensions = dimensions == null ? List.of() : dimensions;
        this.guardContributors = guardContributors == null ? List.of() : guardContributors;
        this.rowCounters = rowCounters == null ? List.of() : rowCounters;
        this.endpointCatalog = endpointCatalog;
        this.dataScopeEndpointCatalog = dataScopeEndpointCatalog;
        this.listConfigMapper = listConfigMapper;
        this.dataScopeResourceRegistry = dataScopeResourceRegistry;
    }

    @Override
    public PermissionProfileView profile() {
        assertInsightReader();
        AuthenticatedUser viewer = AuthContext.requireUser();
        Long institutionId = viewer.orgId();

        List<SystemMenuEntity> menus = menuMapper.selectList(
            new LambdaQueryWrapper<SystemMenuEntity>().eq(SystemMenuEntity::getPortal, PORTAL_ADMIN));
        Map<Long, SystemMenuEntity> menuById = new LinkedHashMap<>();
        for (SystemMenuEntity menu : menus) {
            menuById.put(menu.getId(), menu);
        }
        // 页面 = 挂了路由路径的菜单节点；分组 = 目录节点
        List<SystemMenuEntity> pages = menus.stream()
            .filter(menu -> MENU_TYPE_MENU.equals(menu.getMenuType()))
            .filter(menu -> menu.getPath() != null && !menu.getPath().isBlank())
            .sorted(Comparator.comparing(SystemMenuEntity::getSortNo,
                    Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(SystemMenuEntity::getId))
            .toList();
        Map<Long, SystemMenuEntity> catalogById = new LinkedHashMap<>();
        for (SystemMenuEntity menu : menus) {
            if (MENU_TYPE_CATALOG.equals(menu.getMenuType())) {
                catalogById.put(menu.getId(), menu);
            }
        }

        // 页面入口：角色 → 菜单节点
        Map<Long, Set<Long>> roleIdsByMenu = new LinkedHashMap<>();
        if (!pages.isEmpty()) {
            for (SystemRoleMenuEntity rel : roleMenuMapper.selectList(
                new LambdaQueryWrapper<SystemRoleMenuEntity>()
                    .in(SystemRoleMenuEntity::getMenuId,
                        pages.stream().map(SystemMenuEntity::getId).toList()))) {
                roleIdsByMenu.computeIfAbsent(rel.getMenuId(), key -> new LinkedHashSet<>())
                    .add(rel.getRoleId());
            }
        }
        Map<Long, RoleEntity> roleById = roleById();

        // 页面功能与接口绑定数
        List<SystemFeatureEntity> features = featureMapper.selectList(
            new LambdaQueryWrapper<SystemFeatureEntity>());
        Map<Long, List<SystemFeatureEntity>> featuresByPage = new LinkedHashMap<>();
        for (SystemFeatureEntity feature : features) {
            if (feature.getPageMenuId() != null) {
                featuresByPage.computeIfAbsent(feature.getPageMenuId(), key -> new ArrayList<>())
                    .add(feature);
            }
        }
        Map<Long, Integer> apiCountByFeature = new LinkedHashMap<>();
        Map<Long, List<String>> handlerKeysByFeature = new LinkedHashMap<>();
        Map<Long, Set<String>> resourceCodesByFeature = new LinkedHashMap<>();
        for (SystemFeatureApiEntity api : featureApiMapper.selectList(
            new LambdaQueryWrapper<SystemFeatureApiEntity>())) {
            if (api.getResourceCode() != null && !api.getResourceCode().isBlank()) {
                // 一个列表资源绑定 /page 与 /list 两行，展示时按一个资源计数
                resourceCodesByFeature.computeIfAbsent(api.getFeatureId(), key -> new LinkedHashSet<>())
                    .add(api.getResourceCode().trim());
                continue;
            }
            apiCountByFeature.merge(api.getFeatureId(), 1, Integer::sum);
            handlerKeysByFeature.computeIfAbsent(api.getFeatureId(), key -> new ArrayList<>())
                .add(api.getHandlerKey());
        }
        for (Map.Entry<Long, Set<String>> entry : resourceCodesByFeature.entrySet()) {
            apiCountByFeature.merge(entry.getKey(), entry.getValue().size(), Integer::sum);
        }
        Map<String, String> dataScopeKeyByResource = dataScopeKeyByResource();
        features.sort(Comparator.comparing(SystemFeatureEntity::getSortNo,
            Comparator.nullsLast(Comparator.naturalOrder())));
        Map<String, DataScopeEndpointDescriptor> endpointByHandler = new LinkedHashMap<>();
        if (dataScopeEndpointCatalog != null) {
            for (DataScopeEndpointDescriptor descriptor : dataScopeEndpointCatalog.list()) {
                endpointByHandler.put(descriptor.handlerKey(), descriptor);
            }
        }

        // 守卫登记：menuCode → entry
        Map<String, PageGuardEntry> guardByMenuCode = new LinkedHashMap<>();
        for (PageGuardCatalogContributor contributor : guardContributors) {
            for (PageGuardEntry entry : contributor.entries()) {
                guardByMenuCode.putIfAbsent(entry.menuCode(), entry);
            }
        }

        List<PageProfileView> pageViews = new ArrayList<>();
        for (SystemMenuEntity page : pages) {
            SystemMenuEntity parent = page.getParentId() == null ? null : catalogById.get(page.getParentId());
            boolean systemGroup = parent != null
                && parent.getMenuCode() != null
                && parent.getMenuCode().startsWith("system_");
            PageGuardEntry guard = guardByMenuCode.get(page.getMenuCode());
            List<PageFeatureView> featureViews = new ArrayList<>();
            List<SystemFeatureEntity> pageFeatures = featuresByPage.getOrDefault(page.getId(), List.of());
            for (SystemFeatureEntity feature : pageFeatures) {
                featureViews.add(new PageFeatureView(feature.getFeatureKey(), feature.getFeatureName(),
                    feature.getDescription(), feature.getStatus(), feature.getBuiltIn(),
                    apiCountByFeature.getOrDefault(feature.getId(), 0)));
            }
            List<PageDataScopeResourceView> resourceViews = dataScopeResources(
                pageFeatures, handlerKeysByFeature, endpointByHandler,
                resourceCodesByFeature, dataScopeKeyByResource);
            pageViews.add(new PageProfileView(
                page.getId(),
                page.getMenuCode(),
                page.getMenuName(),
                page.getPath(),
                parent == null ? "" : parent.getMenuName(),
                systemGroup,
                page.getVisible(),
                roleNames(roleIdsByMenu.getOrDefault(page.getId(), Set.of()), roleById),
                featureViews,
                guard != null,
                guard == null ? List.of() : List.copyOf(guard.dimensionKeys()),
                guard == null ? null : guard.note(),
                resourceViews
            ));
        }

        // 维度 × 角色配置矩阵（当前机构视角）
        List<DimensionConfigSummary> dimensionSummaries = buildDimensionMatrix(institutionId, roleById);
        UnboundApiSnapshot unbound = unboundReadApis();

        return new PermissionProfileView(pageViews, dimensionSummaries,
            unbound.views(), unbound.total());
    }

    @Override
    public PermissionExplainView explain(Long userId, String menuCode) {
        assertInsightReader();
        UserAccountEntity target = userAccountMapper.selectById(userId);
        if (target == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "目标账号不存在");
        }
        SystemMenuEntity page = menuMapper.selectOne(new LambdaQueryWrapper<SystemMenuEntity>()
            .eq(SystemMenuEntity::getMenuCode, menuCode)
            .eq(SystemMenuEntity::getPortal, PORTAL_ADMIN));
        if (page == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "页面不存在：" + menuCode);
        }

        // 目标账号的角色与端（与登录签发同口径：只算启用角色）
        List<Long> roleIds = userRoleRelMapper.selectList(
                new LambdaQueryWrapper<UserRoleRelEntity>()
                    .eq(UserRoleRelEntity::getUserId, userId))
            .stream()
            .map(UserRoleRelEntity::getRoleId)
            .distinct()
            .toList();
        Map<Long, RoleEntity> roleById = roleById();
        List<RoleEntity> activeRoles = roleIds.stream()
            .map(roleById::get)
            .filter(role -> role != null && CommonStatus.ACTIVE.equalsIgnoreCase(role.getStatus()))
            .toList();
        List<Long> activeRoleIds = activeRoles.stream().map(RoleEntity::getId).toList();
        Set<String> roleCodes = new LinkedHashSet<>();
        for (RoleEntity role : activeRoles) {
            roleCodes.add(role.getRoleCode());
        }
        boolean platformAdmin = roleCodes.contains(PLATFORM_ADMIN_ROLE);
        String portal = userAccessTokenService.resolvePortal(target.getRegisterSource(), roleCodes);

        // 数据范围：与登录快照同一解析器，动态档位就地展开
        Map<String, DataScopeAssignment> assignments = new LinkedHashMap<>();
        Map<String, DimensionResolution> resolutionByKey = new LinkedHashMap<>();
        if (!platformAdmin) {
            DataScopeContext context = new DataScopeContext(
                target.getId(), target.getInstitutionId(), target.getDepartmentId(), activeRoleIds);
            for (DimensionResolution resolution : dataScopeSnapshotResolver
                .resolveDetailed(context, roleCodes, portal)) {
                resolutionByKey.put(resolution.dimensionKey(), resolution);
                if (resolution.finalAssignment() != null) {
                    assignments.put(resolution.dimensionKey(), resolution.finalAssignment());
                }
            }
        }
        DataScopeInsight insight = new DataScopeInsight(
            target.getId(), target.getInstitutionId(), platformAdmin, assignments);

        // 页面入口
        Set<Long> grantedRoleIds = new LinkedHashSet<>();
        for (SystemRoleMenuEntity rel : roleMenuMapper.selectList(
            new LambdaQueryWrapper<SystemRoleMenuEntity>()
                .eq(SystemRoleMenuEntity::getMenuId, page.getId()))) {
            grantedRoleIds.add(rel.getRoleId());
        }
        List<String> grantedByRoleNames = new ArrayList<>();
        for (RoleEntity role : activeRoles) {
            if (grantedRoleIds.contains(role.getId())) {
                grantedByRoleNames.add(role.getRoleName());
            }
        }
        boolean pageUsable = CommonStatus.ACTIVE.equalsIgnoreCase(page.getStatus())
            && !Boolean.FALSE.equals(page.getVisible());
        boolean accessible = platformAdmin || (pageUsable && !grantedByRoleNames.isEmpty());
        String deniedReason = accessible ? null : (pageUsable
            ? "没有任何启用中的角色被授权该页面"
            : "页面已停用或已隐藏");

        // 页面功能授予情况
        Set<Long> grantedFeatureIds = activeRoleIds.isEmpty()
            ? Set.of()
            : featureGrantService.loadForRoles(activeRoleIds).featureIds();
        List<SystemFeatureEntity> pageFeatures = featureMapper.selectList(
            new LambdaQueryWrapper<SystemFeatureEntity>()
                .eq(SystemFeatureEntity::getPageMenuId, page.getId()));
        pageFeatures.sort(Comparator.comparing(SystemFeatureEntity::getSortNo,
            Comparator.nullsLast(Comparator.naturalOrder())));
        List<ExplainFeatureView> featureViews = new ArrayList<>();
        for (SystemFeatureEntity feature : pageFeatures) {
            featureViews.add(new ExplainFeatureView(feature.getFeatureName(), feature.getDescription(),
                grantedFeatureIds.contains(feature.getId()), feature.getStatus()));
        }

        // 维度解析：页面声明的维度在前，账号受限但页面未声明的维度跟在后面
        PageGuardEntry guard = findGuard(page.getMenuCode());
        List<String> declaredKeys = guard == null ? List.of() : List.copyOf(guard.dimensionKeys());
        Map<String, RoleDataScopeDimension> dimensionByKey = dimensionByKey();
        List<ExplainDimensionView> dimensionViews = new ArrayList<>();
        List<String> otherRestricted = new ArrayList<>();
        LinkedHashSet<String> orderedKeys = new LinkedHashSet<>(declaredKeys);
        orderedKeys.addAll(resolutionByKey.keySet());
        for (String dimensionKey : orderedKeys) {
            DimensionResolution resolution = resolutionByKey.get(dimensionKey);
            RoleDataScopeDimension dimension = dimensionByKey.get(dimensionKey);
            boolean declared = declaredKeys.contains(dimensionKey);
            boolean restricted = resolution != null && resolution.restricted();
            if (!declared && restricted) {
                otherRestricted.add(dimension == null ? dimensionKey : dimension.dimensionLabel());
            }
            dimensionViews.add(buildDimensionView(page.getMenuCode(), dimensionKey, dimension,
                declared, resolution, insight, roleById));
        }

        // 警告与说明
        List<String> warnings = new ArrayList<>();
        if (platformAdmin) {
            warnings.add("目标账号持有平台管理员角色，不受任何数据范围限制");
        }
        if (guard == null) {
            warnings.add("该页面未登记数据范围收窄情况：数据范围配置对它是否生效无法确认，请先补登记");
        } else if (guard.dimensionKeys().isEmpty()) {
            warnings.add("该页面没有数据范围收窄：" + guard.note());
        }
        if (!accessible && !platformAdmin) {
            warnings.add("该账号当前无法进入此页面：" + deniedReason);
        }
        if (target.getInstitutionId() == null) {
            warnings.add("目标账号未归属任何机构，多数数据范围守卫会按拒绝处理");
        }
        for (ExplainDimensionView view : dimensionViews) {
            if (!view.unconfiguredRoleNames().isEmpty()) {
                warnings.add("维度「" + view.dimensionLabel() + "」有参与但未配置的角色（"
                    + String.join("、", view.unconfiguredRoleNames()) + "），整体被放大成不限制");
            }
        }

        InstitutionEntity institution = target.getInstitutionId() == null
            ? null
            : institutionMapper.selectById(target.getInstitutionId());
        ExplainUserView userView = new ExplainUserView(target.getId(), target.getUsername(),
            target.getDisplayName(), target.getInstitutionId(),
            institution == null ? null : institution.getOrgName(),
            activeRoles.stream().map(RoleEntity::getRoleName).toList(),
            List.copyOf(roleCodes));

        return new PermissionExplainView(userView, platformAdmin,
            new ExplainPageView(page.getId(), page.getMenuCode(), page.getMenuName(), page.getPath()),
            new ExplainEntryView(accessible, grantedByRoleNames, deniedReason),
            featureViews, dimensionViews, otherRestricted, warnings);
    }

    // ---- 组装辅助 ----

    private ExplainDimensionView buildDimensionView(String menuCode,
                                                    String dimensionKey,
                                                    RoleDataScopeDimension dimension,
                                                    boolean declared,
                                                    DimensionResolution resolution,
                                                    DataScopeInsight insight,
                                                    Map<Long, RoleEntity> roleById) {
        boolean restricted = resolution != null && resolution.restricted();
        String level = null;
        String levelLabel = null;
        String levelHint = null;
        boolean dynamicRelated = false;
        List<ExplainValueView> values = List.of();
        List<String> participatingNames = List.of();
        List<String> configuredNames = List.of();
        List<String> unconfiguredNames = List.of();
        String note = null;
        if (resolution == null) {
            note = "账号没有任何角色参与该维度，守卫不追加收窄条件";
        } else {
            participatingNames = roleNames(resolution.participatingRoleIds(), roleById);
            Set<Long> unconfiguredIds = resolution.unconfiguredRoleIds();
            List<String> unconfigured = new ArrayList<>();
            List<String> configured = new ArrayList<>();
            for (Map.Entry<Long, ResolvedDataScope> entry : resolution.perRole().entrySet()) {
                RoleEntity role = roleById.get(entry.getKey());
                String name = role == null ? String.valueOf(entry.getKey()) : role.getRoleName();
                if (entry.getValue() == null || !entry.getValue().restricted()) {
                    unconfigured.add(name);
                } else {
                    configured.add(name);
                }
            }
            unconfiguredNames = List.copyOf(unconfigured);
            configuredNames = List.copyOf(configured);
            if (!restricted) {
                levelLabel = "不限制";
                if (!unconfiguredIds.isEmpty()) {
                    note = "参与角色中有人未配置，整体按不限制处理";
                } else {
                    note = "参与角色全部配置为最宽档位，等同不限制";
                }
            } else {
                ResolvedDataScope combined = resolution.combined();
                String resolvedLevel = combined.level();
                level = resolvedLevel;
                dynamicRelated = DataScopeLevel.RELATED.equals(resolvedLevel);
                RoleDataScopeLevel declaredLevel = dimension == null ? null : dimension.levels().stream()
                    .filter(item -> resolvedLevel.equals(item.code()))
                    .findFirst().orElse(null);
                levelLabel = declaredLevel == null
                    ? DataScopeLevel.defaultLabel(resolvedLevel)
                    : declaredLevel.label();
                levelHint = declaredLevel == null ? null : declaredLevel.hint();
                DataScopeAssignment assignment = resolution.finalAssignment();
                if (assignment != null && !assignment.values().isEmpty()) {
                    values = valueNames(dimension, assignment.values());
                } else if (assignment != null && assignment.values().isEmpty()
                    && DataScopeLevel.CUSTOM.equals(assignment.level())) {
                    note = "白名单为空集：按失败方向收紧，看不到任何节点";
                }
            }
        }
        PageRowCounter counter = rowCounters.stream()
            .filter(item -> menuCode.equals(item.menuCode()))
            .findFirst().orElse(null);
        Long rowCount = null;
        String rowLabel = null;
        if (counter != null) {
            try {
                rowCount = counter.count(insight);
                rowLabel = counter.rowLabel();
            } catch (RuntimeException ignored) {
                // 估算失败不影响解释主体
            }
        }
        return new ExplainDimensionView(dimensionKey,
            dimension == null ? dimensionKey : dimension.dimensionLabel(),
            declared, restricted, level, levelLabel, levelHint, values,
            participatingNames, configuredNames, unconfiguredNames, dynamicRelated,
            rowCount, rowLabel, note);
    }

    private DimensionConfigSummary dimensionSummary(RoleDataScopeDimension dimension,
                                                    Map<Long, String> levelByRole,
                                                    Map<Long, RoleEntity> roleById) {
        List<RoleDimensionLevel> levels = new ArrayList<>();
        for (Map.Entry<Long, RoleEntity> entry : new TreeMap<>(roleById).entrySet()) {
            RoleEntity role = entry.getValue();
            if (!CommonStatus.ACTIVE.equalsIgnoreCase(role.getStatus())) {
                continue;
            }
            String level = levelByRole.get(entry.getKey());
            levels.add(new RoleDimensionLevel(role.getId(), role.getRoleCode(), role.getRoleName(),
                level, level == null ? "未配置" : levelLabel(dimension, level)));
        }
        return new DimensionConfigSummary(dimension.dimensionKey(), dimension.dimensionLabel(), levels);
    }

    private List<DimensionConfigSummary> buildDimensionMatrix(Long institutionId,
                                                              Map<Long, RoleEntity> roleById) {
        List<DimensionConfigSummary> result = new ArrayList<>();
        List<RoleDataScopeDimension> ordered = new ArrayList<>(dimensions);
        ordered.sort(Comparator.comparingInt(RoleDataScopeDimension::order));
        for (RoleDataScopeDimension dimension : ordered) {
            Map<Long, String> levelByRole = new LinkedHashMap<>();
            if (institutionId != null) {
                for (RoleDataScopeEntity row : roleDataScopeMapper.selectList(
                    new LambdaQueryWrapper<RoleDataScopeEntity>()
                        .eq(RoleDataScopeEntity::getScopeType, dimension.dimensionKey())
                        .eq(RoleDataScopeEntity::getInstitutionId, institutionId))) {
                    levelByRole.putIfAbsent(row.getRoleId(), row.getScopeLevel());
                }
            }
            result.add(dimensionSummary(dimension, levelByRole, roleById));
        }
        return result;
    }

    private String levelLabel(RoleDataScopeDimension dimension, String level) {
        if (dimension != null) {
            for (RoleDataScopeLevel candidate : dimension.levels()) {
                if (level.equals(candidate.code())) {
                    return candidate.label();
                }
            }
        }
        return DataScopeLevel.defaultLabel(level);
    }

    private List<ExplainValueView> valueNames(RoleDataScopeDimension dimension, Set<Long> values) {
        if (dimension == null || values.isEmpty()) {
            return values.stream()
                .map(value -> new ExplainValueView(value, String.valueOf(value)))
                .toList();
        }
        Map<Long, String> nameById = new LinkedHashMap<>();
        try {
            for (RoleDataScopeOption option : dimension.options(insightInstitutionId())) {
                if (option.value() != null && option.name() != null) {
                    nameById.put(option.value(), option.name());
                }
            }
        } catch (RuntimeException ignored) {
            // 选项加载失败时退化为直接显示 ID
        }
        List<ExplainValueView> result = new ArrayList<>();
        for (Long value : values) {
            result.add(new ExplainValueView(value, nameById.getOrDefault(value, String.valueOf(value))));
        }
        return result;
    }

    private Long insightInstitutionId() {
        AuthenticatedUser viewer = AuthContext.currentUser().orElse(null);
        return viewer == null ? null : viewer.orgId();
    }

    private UnboundApiSnapshot unboundReadApis() {
        Set<String> boundKeys = new LinkedHashSet<>();
        for (SystemFeatureApiEntity api : featureApiMapper.selectList(
            new LambdaQueryWrapper<SystemFeatureApiEntity>())) {
            boundKeys.add(api.getHandlerKey());
        }
        List<UnboundApiView> views = new ArrayList<>();
        int total = 0;
        for (FeatureEndpointDescriptor descriptor : endpointCatalog.list()) {
            if (descriptor.write() || boundKeys.contains(descriptor.handlerKey())) {
                continue;
            }
            total++;
            if (views.size() < UNBOUND_API_LIMIT) {
                views.add(new UnboundApiView(descriptor.httpMethod(), descriptor.path(),
                    descriptor.summary(), descriptor.moduleLabel()));
            }
        }
        return new UnboundApiSnapshot(views, total);
    }

    private record UnboundApiSnapshot(List<UnboundApiView> views, int total) {
    }

    private PageGuardEntry findGuard(String menuCode) {
        for (PageGuardCatalogContributor contributor : guardContributors) {
            for (PageGuardEntry entry : contributor.entries()) {
                if (menuCode.equals(entry.menuCode())) {
                    return entry;
                }
            }
        }
        return null;
    }

    /**
     * 页面资源绑定：页面功能绑定的接口 → 接口上的 @DataScope → 资源定义。
     * 同一资源被多个接口声明时合并模式，避免页面上重复展示。
     */
    private List<PageDataScopeResourceView> dataScopeResources(
        List<SystemFeatureEntity> pageFeatures,
        Map<Long, List<String>> handlerKeysByFeature,
        Map<String, DataScopeEndpointDescriptor> endpointByHandler,
        Map<Long, Set<String>> resourceCodesByFeature,
        Map<String, String> dataScopeKeyByResource) {
        Map<String, ResourceAccumulator> byResource = new LinkedHashMap<>();
        for (SystemFeatureEntity feature : pageFeatures) {
            for (String handlerKey : handlerKeysByFeature.getOrDefault(feature.getId(), List.of())) {
                DataScopeEndpointDescriptor descriptor = endpointByHandler.get(handlerKey);
                if (descriptor == null) {
                    continue;
                }
                for (DataScopeResource resource : descriptor.resources()) {
                    ResourceAccumulator accumulator = byResource.computeIfAbsent(
                        resource.key(), key -> new ResourceAccumulator(resource));
                    accumulator.modes.add(descriptor.mode().name());
                }
            }
            // 通用列表资源：数据范围资源键来自列表配置，资源定义仍在数据范围注册表
            for (String resourceCode : resourceCodesByFeature.getOrDefault(feature.getId(), Set.of())) {
                String dataScopeKey = dataScopeKeyByResource.get(resourceCode);
                if (dataScopeKey == null || dataScopeResourceRegistry == null) {
                    continue;
                }
                DataScopeResource resource = dataScopeResourceRegistry.find(dataScopeKey).orElse(null);
                if (resource == null) {
                    continue;
                }
                ResourceAccumulator accumulator = byResource.computeIfAbsent(
                    resource.key(), key -> new ResourceAccumulator(resource));
                accumulator.modes.add("LIST_CONFIG");
            }
        }
        List<PageDataScopeResourceView> result = new ArrayList<>();
        for (ResourceAccumulator accumulator : byResource.values()) {
            DataScopeResource resource = accumulator.resource;
            List<DataScopeBindingView> bindings = resource.bindings().stream()
                .map(binding -> new DataScopeBindingView(
                    binding.dimensionKey(),
                    binding.column(),
                    binding.mode().name(),
                    binding.mode() == DataScopeColumnMode.WITH_ALL_SENTINEL
                        ? binding.sentinelValue() : null))
                .toList();
            result.add(new PageDataScopeResourceView(
                resource.key(), resource.label(), List.copyOf(accumulator.modes), bindings));
        }
        return result;
    }

    private static final class ResourceAccumulator {
        private final DataScopeResource resource;
        private final Set<String> modes = new LinkedHashSet<>();

        private ResourceAccumulator(DataScopeResource resource) {
            this.resource = resource;
        }
    }

    private Map<String, String> dataScopeKeyByResource() {
        Map<String, String> result = new LinkedHashMap<>();
        if (listConfigMapper == null) {
            return result;
        }
        for (ListConfigEntity config : listConfigMapper.selectList(
            new LambdaQueryWrapper<ListConfigEntity>()
                .select(ListConfigEntity::getResourceCode, ListConfigEntity::getDataScopeResourceKey))) {
            if (config.getResourceCode() != null
                && config.getDataScopeResourceKey() != null
                && !config.getDataScopeResourceKey().isBlank()) {
                result.putIfAbsent(config.getResourceCode(), config.getDataScopeResourceKey().trim());
            }
        }
        return result;
    }

    private Map<String, RoleDataScopeDimension> dimensionByKey() {
        Map<String, RoleDataScopeDimension> result = new LinkedHashMap<>();
        for (RoleDataScopeDimension dimension : dimensions) {
            result.putIfAbsent(dimension.dimensionKey(), dimension);
        }
        return result;
    }

    private Map<Long, RoleEntity> roleById() {
        Map<Long, RoleEntity> result = new LinkedHashMap<>();
        for (RoleEntity role : roleMapper.selectList(new LambdaQueryWrapper<RoleEntity>())) {
            if (role.getId() != null) {
                result.put(role.getId(), role);
            }
        }
        return result;
    }

    private List<String> roleNames(Set<Long> roleIds, Map<Long, RoleEntity> roleById) {
        List<String> result = new ArrayList<>();
        for (Long roleId : roleIds) {
            RoleEntity role = roleById.get(roleId);
            if (role == null) {
                result.add(String.valueOf(roleId));
                continue;
            }
            result.add(CommonStatus.ACTIVE.equalsIgnoreCase(role.getStatus())
                ? role.getRoleName()
                : role.getRoleName() + "（已停用）");
        }
        return result;
    }

    private void assertInsightReader() {
        AuthenticatedUser user = AuthContext.requireUser();
        boolean platformAdmin = user.roles() != null && user.roles().contains(PLATFORM_ADMIN_ROLE);
        boolean roleAssigner = user.featureKeys() != null
            && user.featureKeys().contains(ROLE_ASSIGN_FEATURE_KEY);
        if (!platformAdmin && !roleAssigner) {
            throw new BusinessException(ResultCode.FORBIDDEN,
                "只有平台管理员或持有「授权页面与功能」的账号才能查看权限洞察");
        }
    }
}
