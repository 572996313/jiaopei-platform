package com.cornerstone.core.system.upgrade;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.auth.domain.RoleEntity;
import com.cornerstone.core.auth.mapper.RoleMapper;
import com.cornerstone.core.common.status.CommonStatus;
import com.cornerstone.core.system.controller.UpgradeOrderController;
import com.cornerstone.core.system.controller.UpgradeProjectController;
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
 * 升级治理二期功能引导：给「项目台账」「升级工单」两个页面补页面功能、接口绑定、
 * 菜单入口授权与平台管理员授权（幂等）。
 *
 * <p>与 {@link UpgradeArchiveFeatureRegistrar} 同套路：菜单在 V207 迁移里种，功能行与
 * {@code sys_feature_api} 接口绑定在启动时补齐（存量库不会整库重播种）；页面是静态路由，
 * 不经过通用列表的 {@code GenericListBindingBootstrap}，所以这里按控制器类名从
 * {@link FeatureEndpointCatalog} 取全部接口自行绑定。</p>
 *
 * <p>「升级工单」页建单弹窗要选项目、详情要展示项目偏差，因此项目台账控制器的读接口
 * （项目列表、偏差列表）同时绑定到工单页功能，只授工单页的角色也能加载这两份数据。</p>
 *
 * <p>「新功能默认关闭上线」口径：菜单可见但只授平台管理员，普通角色看不到入口。</p>
 */
@Slf4j
@Component
@Order(106)
public class UpgradeGovernanceFeatureRegistrar implements ApplicationRunner {

    private static final String PROJECT_MENU_CODE = "system_upgrade_projects";
    private static final String PROJECT_FEATURE_KEY = "upgrade-project-manage";
    private static final String PROJECT_FEATURE_NAME = "维护项目台账";
    private static final String PROJECT_FEATURE_DESC = "新增、编辑、删除升级治理项目台账与项目偏差登记"
        + "（项目当前版本与偏差是升级工单核对清单的人工输入）";

    private static final String ORDER_MENU_CODE = "system_upgrade_orders";
    private static final String ORDER_FEATURE_KEY = "upgrade-order-manage";
    private static final String ORDER_FEATURE_NAME = "管理升级工单";
    private static final String ORDER_FEATURE_DESC = "新建升级工单、签核核对清单并推进状态机"
        + "（核对完成 → 回放已验证 → 已执行 → 已验收，验收通过回写项目版本）";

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

    public UpgradeGovernanceFeatureRegistrar(SystemMenuMapper menuMapper,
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
        SystemMenuEntity projectPage = findPage(PROJECT_MENU_CODE);
        SystemMenuEntity orderPage = findPage(ORDER_MENU_CODE);
        if (projectPage == null && orderPage == null) {
            log.warn("升级治理二期引导：找不到页面菜单 {} / {}，跳过功能与接口绑定",
                PROJECT_MENU_CODE, ORDER_MENU_CODE);
            return;
        }
        Integer changed = transactionTemplate.execute(status -> register(projectPage, orderPage));
        permissionCache.refresh();
        if (changed != null && changed > 0) {
            log.info("升级治理二期功能引导完成：新增接口绑定/授权共 {} 条", changed);
        }
    }

    private int register(SystemMenuEntity projectPage, SystemMenuEntity orderPage) {
        int created = 0;
        SystemFeatureEntity projectFeature = projectPage == null ? null
            : ensureFeature(projectPage, PROJECT_FEATURE_KEY, PROJECT_FEATURE_NAME, PROJECT_FEATURE_DESC);
        SystemFeatureEntity orderFeature = orderPage == null ? null
            : ensureFeature(orderPage, ORDER_FEATURE_KEY, ORDER_FEATURE_NAME, ORDER_FEATURE_DESC);
        if (projectFeature != null) {
            created += ensureGrants(projectPage, projectFeature.getId());
        }
        if (orderFeature != null) {
            created += ensureGrants(orderPage, orderFeature.getId());
        }
        String projectController = UpgradeProjectController.class.getName();
        String orderController = UpgradeOrderController.class.getName();
        for (FeatureEndpointDescriptor descriptor : endpointCatalog.list()) {
            if (projectController.equals(descriptor.controllerClass())) {
                if (projectFeature != null) {
                    created += bind(projectFeature.getId(), descriptor.handlerKey());
                }
                // 工单页需要读项目列表与偏差列表：项目控制器的读接口同时绑定到工单功能
                if (orderFeature != null && !descriptor.write()) {
                    created += bind(orderFeature.getId(), descriptor.handlerKey());
                }
            } else if (orderController.equals(descriptor.controllerClass()) && orderFeature != null) {
                created += bind(orderFeature.getId(), descriptor.handlerKey());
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
