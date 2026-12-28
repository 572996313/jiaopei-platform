package com.cornerstone.core.auth;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.auth.controller.SystemUserController;
import com.cornerstone.core.auth.domain.RoleEntity;
import com.cornerstone.core.auth.mapper.RoleMapper;
import com.cornerstone.core.common.status.CommonStatus;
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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 「小程序账号」页功能引导：确保拆页后的新页面（{@code system_users_miniapp}）拥有
 * 自己的页面功能、接口绑定与角色授权。
 *
 * <p>存量库的 {@code sys_feature} 早已初始化，{@code FeatureBootstrap}（{@code @Order(100)}）
 * 不会再次整库播种，新页面的功能与绑定要在这里幂等补齐（与
 * {@code JobTemplateFeatureRegistrar} 同一套路）：</p>
 * <ul>
 *   <li>在「小程序账号」页下确保 {@code miniapp-edit} / {@code miniapp-toggle-status} /
 *       {@code miniapp-deregister} 三条功能（键与 system-users-miniapp 列表配置的动作名同源；
 *       全新库由动作目录播种出同样的行，两条路径文案保持一致）；</li>
 *   <li>接口绑定按最小面走：三个功能都绑用户分页列表（不绑列表页面就 403）；编辑/启停只绑
 *       {@code #update}；注销只绑 {@code #deregister}——不绑 create/resetPassword/updateRoles，
 *       避免小程序页功能放大到建后台号、发密码、改角色；</li>
 *   <li>把「页面 = 入口 + 默认全功能」补齐到存量库：平台管理员与持有该页菜单的角色
 *       默认获得全部三条功能。</li>
 * </ul>
 *
 * <p>注意口径：这些接口本身不按注册来源收窄，持有小程序页功能即对全部账号生效
 * （与后台账号页功能同现状），该边界已写进功能描述，避免按页面名误解授权范围。</p>
 */
@Slf4j
@Component
@Order(160)
public class MiniappUserFeatureRegistrar implements ApplicationRunner {

    private static final String MENU_CODE = "system_users_miniapp";
    private static final String TYPE_MENU = "menu";
    private static final String USER_CONTROLLER = SystemUserController.class.getName();
    private static final String PLATFORM_ADMIN = "PLATFORM_ADMIN";

    /**
     * 功能键 → 定义。文案须与 {@code CoreActionCatalogContributor} 里登记的三个动作保持一致：
     * 全新库走动作目录播种，存量库走这里建档，两边不一致会造成同键两副面孔。
     */
    private static final Map<String, FeatureSpec> FEATURES = new LinkedHashMap<>();

    static {
        FEATURES.put("miniapp-edit", new FeatureSpec("编辑小程序账号",
            "修改小程序账号的显示名称、手机号、状态与备注；接口未按注册来源收窄，作用于全部账号",
            false, 20));
        FEATURES.put("miniapp-toggle-status", new FeatureSpec("停用 / 启用",
            "停用后该账号立即无法登录；接口未按注册来源收窄，作用于全部账号",
            false, 30));
        FEATURES.put("miniapp-deregister", new FeatureSpec("注销小程序账号",
            "物理删除账号并解除业务档案归属，不可恢复；接口未按注册来源收窄，作用于全部账号",
            true, 70));
    }

    private record FeatureSpec(String name, String description, boolean sensitive, int sortNo) {
    }

    private final SystemMenuMapper menuMapper;
    private final SystemFeatureMapper featureMapper;
    private final SystemFeatureApiMapper featureApiMapper;
    private final SystemRoleFeatureMapper roleFeatureMapper;
    private final SystemRoleMenuMapper roleMenuMapper;
    private final RoleMapper roleMapper;
    private final FeatureEndpointCatalog endpointCatalog;
    private final FeaturePermissionCache permissionCache;
    private final TransactionTemplate transactionTemplate;

    public MiniappUserFeatureRegistrar(SystemMenuMapper menuMapper,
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
        SystemMenuEntity page = menuMapper.selectList(new LambdaQueryWrapper<SystemMenuEntity>()
                .eq(SystemMenuEntity::getMenuCode, MENU_CODE)
                .eq(SystemMenuEntity::getMenuType, TYPE_MENU))
            .stream()
            .findFirst()
            .orElse(null);
        if (page == null) {
            log.warn("小程序账号页引导：找不到页面菜单 {}，跳过功能与接口绑定", MENU_CODE);
            return;
        }
        Integer changed = transactionTemplate.execute(status -> register(page));
        permissionCache.refresh();
        if (changed != null && changed > 0) {
            log.info("小程序账号页功能引导完成：新增功能/绑定/授权共 {} 条", changed);
        }
    }

    private int register(SystemMenuEntity page) {
        Map<String, Long> featureIdByKey = new LinkedHashMap<>();
        int created = 0;
        for (Map.Entry<String, FeatureSpec> entry : FEATURES.entrySet()) {
            SystemFeatureEntity existing = featureMapper.selectOne(
                new LambdaQueryWrapper<SystemFeatureEntity>()
                    .eq(SystemFeatureEntity::getFeatureKey, entry.getKey()));
            if (existing != null) {
                featureIdByKey.put(entry.getKey(), existing.getId());
                continue;
            }
            featureIdByKey.put(entry.getKey(), insertFeature(page, entry.getKey(), entry.getValue()));
            created++;
        }
        int bound = bindEndpoints(featureIdByKey);
        int granted = ensureGrants(page, featureIdByKey.values());
        return created + bound + granted;
    }

    /** 功能键唯一键是 (feature_key, deleted)，活跃行至多一条，按键查旧行幂等建档。 */
    private Long insertFeature(SystemMenuEntity page, String featureKey, FeatureSpec spec) {
        SystemFeatureEntity feature = new SystemFeatureEntity();
        feature.setPageMenuId(page.getId());
        feature.setFeatureKey(featureKey);
        feature.setFeatureName(spec.name());
        feature.setDescription(spec.description());
        feature.setSensitiveFlag(spec.sensitive());
        feature.setBuiltIn(Boolean.FALSE);
        feature.setSortNo(spec.sortNo());
        feature.setStatus(CommonStatus.ACTIVE);
        feature.setDeleted(Boolean.FALSE);
        featureMapper.insert(feature);
        return feature.getId();
    }

    /**
     * 按 {@code @FeatureApi} 接口目录给三条功能补绑最小接口面。绑定判重按
     * (featureId|handlerKey)，缺了才补；管理员在维护页解绑（软删）的行经逻辑删除过滤不可见，
     * 重启后会被重建——与 Capability/JobTemplate 两个既有引导器的实际行为一致，
     * 需要严格「解绑不复活」得先在底座补一条能读到软删行的查询。
     */
    private int bindEndpoints(Map<String, Long> featureIdByKey) {
        Set<String> everBound = new HashSet<>();
        for (Long featureId : featureIdByKey.values()) {
            for (SystemFeatureApiEntity api : featureApiMapper.selectList(
                    new LambdaQueryWrapper<SystemFeatureApiEntity>()
                        .eq(SystemFeatureApiEntity::getFeatureId, featureId))) {
                everBound.add(featureId + "|" + api.getHandlerKey());
            }
        }
        int inserted = 0;
        for (FeatureEndpointDescriptor descriptor : endpointCatalog.list()) {
            if (!USER_CONTROLLER.equals(descriptor.controllerClass())) {
                continue;
            }
            String handlerKey = descriptor.handlerKey();
            for (Map.Entry<String, Long> entry : featureIdByKey.entrySet()) {
                if (!shouldBind(entry.getKey(), handlerKey)) {
                    continue;
                }
                if (!everBound.add(entry.getValue() + "|" + handlerKey)) {
                    continue;
                }
                SystemFeatureApiEntity api = new SystemFeatureApiEntity();
                api.setFeatureId(entry.getValue());
                api.setHandlerKey(handlerKey);
                api.setResourceCode("");
                api.setDeleted(Boolean.FALSE);
                featureApiMapper.insert(api);
                inserted++;
            }
        }
        return inserted;
    }

    /** 功能键 × 用户控制器 handler 的最小绑定面；键集见类注释。 */
    private boolean shouldBind(String featureKey, String handlerKey) {
        if (handlerKey.contains("#page(")) {
            // 三个功能都绑分页列表：页面一项功能都没有的角色连列表都打不开
            return true;
        }
        if (handlerKey.contains("#update(")) {
            return "miniapp-edit".equals(featureKey) || "miniapp-toggle-status".equals(featureKey);
        }
        if (handlerKey.contains("#deregister(")) {
            return "miniapp-deregister".equals(featureKey);
        }
        return false;
    }

    /** 平台管理员与持有该页菜单的角色补授全部功能（页面 = 入口 + 默认全功能）。 */
    private int ensureGrants(SystemMenuEntity page, Iterable<Long> featureIds) {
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
            for (Long featureId : featureIds) {
                Long count = roleFeatureMapper.selectCount(
                    new LambdaQueryWrapper<SystemRoleFeatureEntity>()
                        .eq(SystemRoleFeatureEntity::getRoleId, roleId)
                        .eq(SystemRoleFeatureEntity::getFeatureId, featureId));
                if (count != null && count > 0) {
                    continue;
                }
                SystemRoleFeatureEntity relation = new SystemRoleFeatureEntity();
                relation.setRoleId(roleId);
                relation.setFeatureId(featureId);
                relation.setDeleted(Boolean.FALSE);
                roleFeatureMapper.insert(relation);
                inserted++;
            }
        }
        return inserted;
    }
}
