package com.cornerstone.core.system.upgrade;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.common.status.CommonStatus;
import com.cornerstone.core.system.domain.SystemFeatureEntity;
import com.cornerstone.core.system.domain.SystemMenuEntity;
import com.cornerstone.core.system.domain.SystemRoleFeatureEntity;
import com.cornerstone.core.system.domain.SystemRoleMenuEntity;
import com.cornerstone.core.auth.domain.RoleEntity;
import com.cornerstone.core.auth.mapper.RoleMapper;
import com.cornerstone.core.system.feature.FeaturePermissionCache;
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
 * 迁移档案页功能引导（升级治理一期）：给「迁移档案」页补页面功能、菜单入口授权
 * 并授平台管理员，接口绑定交给 {@code GenericListBindingBootstrap}（{@code @Order(110)}）——
 * 本引导器必须跑在它之前（{@code @Order(105)}），功能行先落库，资源绑定才会按
 * 「页面下全部功能」初始化。与 {@code MiniappUserFeatureRegistrar} 同套路：
 * 存量库 {@code FeatureBootstrap}（{@code @Order(100)}）不会整库重播种，新页面的
 * 功能要在这里幂等补齐。
 *
 * <p>菜单入口授权（sys_role_menu）与功能授权（sys_role_feature）都要补：
 * 侧边栏入口由角色菜单授权驱动，只授功能不授菜单时页面存在但侧边栏看不到，
 * 首次落地时漏的就是这一半。</p>
 *
 * <p>「新功能默认关闭上线」口径：菜单可见但只授平台管理员，普通角色看不到入口；
 * 项目侧要开放时在「角色管理」里勾页面即可（页面 = 入口 + 默认全功能）。</p>
 */
@Slf4j
@Component
@Order(105)
public class UpgradeArchiveFeatureRegistrar implements ApplicationRunner {

    private static final String MENU_CODE = "system_upgrade_migrations";
    private static final String FEATURE_KEY = "upgrade-archive-view";
    private static final String FEATURE_NAME = "查看迁移档案";
    private static final String PLATFORM_ADMIN = "PLATFORM_ADMIN";

    private final SystemMenuMapper menuMapper;
    private final SystemFeatureMapper featureMapper;
    private final SystemRoleFeatureMapper roleFeatureMapper;
    private final SystemRoleMenuMapper roleMenuMapper;
    private final RoleMapper roleMapper;
    private final FeaturePermissionCache permissionCache;
    private final TransactionTemplate transactionTemplate;

    public UpgradeArchiveFeatureRegistrar(SystemMenuMapper menuMapper,
                                          SystemFeatureMapper featureMapper,
                                          SystemRoleFeatureMapper roleFeatureMapper,
                                          SystemRoleMenuMapper roleMenuMapper,
                                          RoleMapper roleMapper,
                                          FeaturePermissionCache permissionCache,
                                          TransactionTemplate transactionTemplate) {
        this.menuMapper = menuMapper;
        this.featureMapper = featureMapper;
        this.roleFeatureMapper = roleFeatureMapper;
        this.roleMenuMapper = roleMenuMapper;
        this.roleMapper = roleMapper;
        this.permissionCache = permissionCache;
        this.transactionTemplate = transactionTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        SystemMenuEntity page = menuMapper.selectList(new LambdaQueryWrapper<SystemMenuEntity>()
                .eq(SystemMenuEntity::getMenuCode, MENU_CODE)
                .eq(SystemMenuEntity::getMenuType, "menu"))
            .stream()
            .findFirst()
            .orElse(null);
        if (page == null) {
            // 菜单在迁移里种（V206），跑到这里还没有说明迁移未执行或被清理，提示即可
            log.warn("迁移档案页引导：找不到页面菜单 {}，跳过功能补种", MENU_CODE);
            return;
        }
        Integer changed = transactionTemplate.execute(status -> register(page));
        permissionCache.refresh();
        if (changed != null && changed > 0) {
            log.info("迁移档案页功能引导完成：新增功能/授权共 {} 条", changed);
        }
    }

    private int register(SystemMenuEntity page) {
        int created = 0;
        SystemFeatureEntity feature = featureMapper.selectOne(
            new LambdaQueryWrapper<SystemFeatureEntity>()
                .eq(SystemFeatureEntity::getFeatureKey, FEATURE_KEY));
        if (feature == null) {
            feature = new SystemFeatureEntity();
            feature.setPageMenuId(page.getId());
            feature.setFeatureKey(FEATURE_KEY);
            feature.setFeatureName(FEATURE_NAME);
            feature.setDescription("查看迁移档案（升级治理读模型）：两轨迁移的分类与违规标注，"
                + "升级工单核对清单的数据源。档案由启动扫描器自动登记，页面只读。");
            feature.setSensitiveFlag(Boolean.FALSE);
            feature.setBuiltIn(Boolean.FALSE);
            feature.setSortNo(10);
            feature.setStatus(CommonStatus.ACTIVE);
            feature.setDeleted(Boolean.FALSE);
            featureMapper.insert(feature);
            created++;
        }
        created += ensureGrants(page, feature.getId());
        return created;
    }

    /**
     * 平台管理员补「菜单入口 + 功能」两条授权（幂等：按角色×菜单 / 角色×功能判存在）。
     * 已持有该页菜单的其他角色也补齐功能，但菜单入口只补给平台管理员——页面入口
     * 授权是管理员在「角色管理」里的决策，引导器不替管理员扩散。
     */
    private int ensureGrants(SystemMenuEntity page, Long featureId) {
        Set<Long> roleIds = new LinkedHashSet<>();
        RoleEntity platformAdmin = roleMapper.selectOne(new LambdaQueryWrapper<RoleEntity>()
            .eq(RoleEntity::getRoleCode, PLATFORM_ADMIN));
        if (platformAdmin != null) {
            roleIds.add(platformAdmin.getId());
        }
        // 已有该页菜单授权的角色：功能默认跟着给齐（菜单 = 入口 + 默认全功能）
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
            if (count == 0) {
                SystemRoleFeatureEntity grant = new SystemRoleFeatureEntity();
                grant.setRoleId(roleId);
                grant.setFeatureId(featureId);
                grant.setDeleted(Boolean.FALSE);
                roleFeatureMapper.insert(grant);
                inserted++;
            }
        }
        // 菜单入口授权：只补平台管理员（角色菜单授权是管理员的决策面，不自动扩散）
        if (platformAdmin != null) {
            Long menuCount = roleMenuMapper.selectCount(
                new LambdaQueryWrapper<SystemRoleMenuEntity>()
                    .eq(SystemRoleMenuEntity::getRoleId, platformAdmin.getId())
                    .eq(SystemRoleMenuEntity::getMenuId, page.getId()));
            if (menuCount == 0) {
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
}
