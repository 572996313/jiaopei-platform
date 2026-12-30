package com.cornerstone.core.system.upgrade;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.auth.domain.RoleEntity;
import com.cornerstone.core.auth.mapper.RoleMapper;
import com.cornerstone.core.common.status.CommonStatus;
import com.cornerstone.core.system.controller.UpgradeDashboardController;
import com.cornerstone.core.system.controller.UpgradeRuleController;
import com.cornerstone.core.system.domain.SystemFeatureApiEntity;
import com.cornerstone.core.system.domain.SystemFeatureEntity;
import com.cornerstone.core.system.domain.SystemMenuEntity;
import com.cornerstone.core.system.domain.SystemRoleFeatureEntity;
import com.cornerstone.core.system.domain.SystemRoleMenuEntity;
import com.cornerstone.core.system.feature.FeatureEndpointCatalog;
import com.cornerstone.core.system.feature.FeatureEndpointDescriptor;
import com.cornerstone.core.system.feature.FeaturePermissionCache;
import com.cornerstone.core.system.mapper.SystemFeatureApiMapper;
import com.cornerstone.core.system.mapper.SystemFeatureMapper;
import com.cornerstone.core.system.mapper.SystemMenuMapper;
import com.cornerstone.core.system.mapper.SystemRoleFeatureMapper;
import com.cornerstone.core.system.mapper.SystemRoleMenuMapper;
import java.util.LinkedHashSet;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 升级治理三期功能引导：给「监督看板」「规则维护」两个页面补页面功能、接口绑定、
 * 菜单入口授权与平台管理员授权（幂等）。
 *
 * <p>与 {@link UpgradeGovernanceFeatureRegistrar} 同套路：菜单在 V208 迁移里种，功能行与
 * {@code sys_feature_api} 接口绑定在启动时补齐（存量库不会整库重播种）；页面是静态路由，
 * 不经过通用列表的 {@code GenericListBindingBootstrap}，所以这里按控制器类名从
 * {@link FeatureEndpointCatalog} 取全部接口自行绑定。</p>
 *
 * <p>监督看板页拆两个功能：读接口（看板 + 巡检历史）绑「查看监督看板」，写接口（立即巡检）
 * 绑「发起升级巡检」——只授查看的角色能看看板、不能触发巡检落记录。规则维护页
 * （检查规则 + 种子表清单）共用一个功能「维护升级规则」。</p>
 *
 * <p>「新功能默认关闭上线」口径：菜单可见但只授平台管理员，普通角色看不到入口。</p>
 */
@Slf4j
@Component
@Order(107)
public class UpgradeSupervisionFeatureRegistrar implements ApplicationRunner {

    private static final String DASHBOARD_MENU_CODE = "system_upgrade_dashboard";
    private static final String DASHBOARD_VIEW_KEY = "upgrade-dashboard-view";
    private static final String DASHBOARD_VIEW_NAME = "查看监督看板";
    private static final String DASHBOARD_VIEW_DESC = "查看升级治理监督看板：迁移合规、项目滞后、"
        + "未闭环工单与巡检历史（只读对账，不改业务数据）";
    private static final String DASHBOARD_INSPECT_KEY = "upgrade-dashboard-inspect";
    private static final String DASHBOARD_INSPECT_NAME = "发起升级巡检";
    private static final String DASHBOARD_INSPECT_DESC = "手动发起一次升级治理巡检并落巡检记录快照";

    private static final String RULE_MENU_CODE = "system_upgrade_rules";
    private static final String RULE_FEATURE_KEY = "upgrade-rule-manage";
    private static final String RULE_FEATURE_NAME = "维护升级规则";
    private static final String RULE_FEATURE_DESC = "维护升级治理检查规则（启停/名称/说明/严重度/排序/备注）"
        + "与种子表清单（新增/删除）；规则键与代码检查实现一一对应，不可改";

    private static final String PLATFORM_ADMIN = "PLATFORM_ADMIN";

    private final SystemMenuMapper menuMapper;
    private final SystemFeatureMapper featureMapper;
    private final SystemFeatureApiMapper featureApiMapper;
    private final SystemRoleFeatureMapper roleFeatureMapper;
    private final SystemRoleMenuMapper roleMenuMapper;
    private final RoleMapper roleMapper;
    private final FeatureEndpointCatalog endpointCatalog;
    private final FeaturePermissionCache permissionCache;
    private final TransactionTemplate transactionTemplate;

    public UpgradeSupervisionFeatureRegistrar(SystemMenuMapper menuMapper,
                                              SystemFeatureMapper featureMapper,
                                              SystemFeatureApiMapper featureApiMapper,
                                              SystemRoleFeatureMapper roleFeatureMapper,
                                              SystemRoleMenuMapper roleMenuMapper,
                                              RoleMapper roleMapper,
                                              FeatureEndpointCatalog endpointCatalog,
                                              FeaturePermissionCache permissionCache,
                                              TransactionTemplate transactionTemplate) {
        this.menuMapper = menuMapper;
        this.featureMapper = featureMapper;
        this.featureApiMapper = featureApiMapper;
        this.roleFeatureMapper = roleFeatureMapper;
        this.roleMenuMapper = roleMenuMapper;
        this.roleMapper = roleMapper;
        this.endpointCatalog = endpointCatalog;
        this.permissionCache = permissionCache;
        this.transactionTemplate = transactionTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        SystemMenuEntity dashboardPage = findPage(DASHBOARD_MENU_CODE);
        SystemMenuEntity rulePage = findPage(RULE_MENU_CODE);
        if (dashboardPage == null && rulePage == null) {
            log.warn("升级治理三期引导：找不到页面菜单 {} / {}，跳过功能与接口绑定",
                DASHBOARD_MENU_CODE, RULE_MENU_CODE);
            return;
        }
        Integer changed = transactionTemplate.execute(status -> register(dashboardPage, rulePage));
        permissionCache.refresh();
        if (changed != null && changed > 0) {
            log.info("升级治理三期功能引导完成：新增功能/接口绑定/授权共 {} 条", changed);
        }
    }

    private int register(SystemMenuEntity dashboardPage, SystemMenuEntity rulePage) {
        int created = 0;
        SystemFeatureEntity viewFeature = dashboardPage == null ? null
            : ensureFeature(dashboardPage, DASHBOARD_VIEW_KEY, DASHBOARD_VIEW_NAME, DASHBOARD_VIEW_DESC);
        SystemFeatureEntity inspectFeature = dashboardPage == null ? null
            : ensureFeature(dashboardPage, DASHBOARD_INSPECT_KEY, DASHBOARD_INSPECT_NAME,
                DASHBOARD_INSPECT_DESC);
        SystemFeatureEntity ruleFeature = rulePage == null ? null
            : ensureFeature(rulePage, RULE_FEATURE_KEY, RULE_FEATURE_NAME, RULE_FEATURE_DESC);
        if (viewFeature != null) {
            created += ensureGrants(dashboardPage, viewFeature.getId());
        }
        if (inspectFeature != null) {
            created += ensureGrants(dashboardPage, inspectFeature.getId());
        }
        if (ruleFeature != null) {
            created += ensureGrants(rulePage, ruleFeature.getId());
        }
        String dashboardController = UpgradeDashboardController.class.getName();
        String ruleController = UpgradeRuleController.class.getName();
        for (FeatureEndpointDescriptor descriptor : endpointCatalog.list()) {
            if (dashboardController.equals(descriptor.controllerClass())) {
                if (descriptor.write()) {
                    if (inspectFeature != null) {
                        created += bind(inspectFeature.getId(), descriptor.handlerKey());
                    }
                } else if (viewFeature != null) {
                    created += bind(viewFeature.getId(), descriptor.handlerKey());
                }
            } else if (ruleController.equals(descriptor.controllerClass()) && ruleFeature != null) {
                created += bind(ruleFeature.getId(), descriptor.handlerKey());
            }
        }
        return created;
    }

    private SystemMenuEntity findPage(String menuCode) {
        return menuMapper.selectList(new LambdaQueryWrapper<SystemMenuEntity>()
                .eq(SystemMenuEntity::getMenuCode, menuCode)
                .eq(SystemMenuEntity::getMenuType, "menu"))
            .stream()
            .findFirst()
            .orElse(null);
    }

    private SystemFeatureEntity ensureFeature(SystemMenuEntity page, String featureKey,
                                              String featureName, String description) {
        SystemFeatureEntity existing = featureMapper.selectOne(new LambdaQueryWrapper<SystemFeatureEntity>()
            .eq(SystemFeatureEntity::getFeatureKey, featureKey));
        if (existing != null) {
            return existing;
        }
        SystemFeatureEntity feature = new SystemFeatureEntity();
        feature.setPageMenuId(page.getId());
        feature.setFeatureKey(featureKey);
        feature.setFeatureName(featureName);
        feature.setDescription(description);
        feature.setSensitiveFlag(Boolean.FALSE);
        feature.setBuiltIn(Boolean.FALSE);
        feature.setSortNo(10);
        feature.setStatus(CommonStatus.ACTIVE);
        feature.setDeleted(Boolean.FALSE);
        featureMapper.insert(feature);
        return feature;
    }

    /**
     * 平台管理员补「菜单入口 + 功能」两条授权；已持有该页菜单的其他角色也补齐功能
     * （菜单 = 入口 + 默认全功能），菜单入口不替管理员扩散。
     */
    private int ensureGrants(SystemMenuEntity page, Long featureId) {
        Set<Long> roleIds = new LinkedHashSet<>();
        RoleEntity platformAdmin = roleMapper.selectOne(new LambdaQueryWrapper<RoleEntity>()
            .eq(RoleEntity::getRoleCode, PLATFORM_ADMIN));
        if (platformAdmin != null) {
            roleIds.add(platformAdmin.getId());
        }
        for (SystemRoleMenuEntity grant : roleMenuMapper.selectList(
                new LambdaQueryWrapper<SystemRoleMenuEntity>()
                    .eq(SystemRoleMenuEntity::getMenuId, page.getId()))) {
            roleIds.add(grant.getRoleId());
        }
        int inserted = 0;
        for (Long roleId : roleIds) {
            Long count = roleFeatureMapper.selectCount(
                new LambdaQueryWrapper<SystemRoleFeatureEntity>()
                    .eq(SystemRoleFeatureEntity::getRoleId, roleId)
                    .eq(SystemRoleFeatureEntity::getFeatureId, featureId));
            if (count == null || count == 0) {
                SystemRoleFeatureEntity grant = new SystemRoleFeatureEntity();
                grant.setRoleId(roleId);
                grant.setFeatureId(featureId);
                grant.setDeleted(Boolean.FALSE);
                roleFeatureMapper.insert(grant);
                inserted++;
            }
        }
        if (platformAdmin != null) {
            Long menuCount = roleMenuMapper.selectCount(
                new LambdaQueryWrapper<SystemRoleMenuEntity>()
                    .eq(SystemRoleMenuEntity::getRoleId, platformAdmin.getId())
                    .eq(SystemRoleMenuEntity::getMenuId, page.getId()));
            if (menuCount == null || menuCount == 0) {
                SystemRoleMenuEntity grant = new SystemRoleMenuEntity();
                grant.setRoleId(platformAdmin.getId());
                grant.setMenuId(page.getId());
                grant.setDeleted(Boolean.FALSE);
                roleMenuMapper.insert(grant);
                inserted++;
            }
        }
        return inserted;
    }

    private int bind(Long featureId, String handlerKey) {
        Long count = featureApiMapper.selectCount(new LambdaQueryWrapper<SystemFeatureApiEntity>()
            .eq(SystemFeatureApiEntity::getFeatureId, featureId)
            .eq(SystemFeatureApiEntity::getHandlerKey, handlerKey));
        if (count != null && count > 0) {
            return 0;
        }
        SystemFeatureApiEntity api = new SystemFeatureApiEntity();
        api.setFeatureId(featureId);
        api.setHandlerKey(handlerKey);
        api.setDeleted(Boolean.FALSE);
        featureApiMapper.insert(api);
        return 1;
    }
}
