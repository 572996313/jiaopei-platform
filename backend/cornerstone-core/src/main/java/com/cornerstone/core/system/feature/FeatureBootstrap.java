package com.cornerstone.core.system.feature;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.auth.domain.RoleEntity;
import com.cornerstone.core.auth.mapper.RoleMapper;
import com.cornerstone.core.system.action.ActionCatalogContributor;
import com.cornerstone.core.system.action.ActionDefinition;
import com.cornerstone.core.common.status.CommonStatus;
import com.cornerstone.core.system.domain.SystemFeatureApiEntity;
import com.cornerstone.core.system.domain.SystemFeatureEntity;
import com.cornerstone.core.system.domain.SystemMenuEntity;
import com.cornerstone.core.system.domain.SystemRoleFeatureEntity;
import com.cornerstone.core.system.domain.SystemRoleMenuEntity;
import com.cornerstone.core.system.mapper.SystemFeatureApiMapper;
import com.cornerstone.core.system.mapper.SystemFeatureMapper;
import com.cornerstone.core.system.mapper.SystemMenuMapper;
import com.cornerstone.core.system.mapper.SystemRoleFeatureMapper;
import com.cornerstone.core.system.mapper.SystemRoleMenuMapper;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 页面功能引导：把代码登记的动作变成功能，并按接口声明维护绑定。
 *
 * <p>{@code sys_feature} 为空时一次性播种（一个事务，失败不留半套数据）：
 * 代码登记的动作（ActionCatalogContributor）变成功能；接口声明了但动作没覆盖的功能键
 * 按同名菜单节点补种（页面节点挂本页、按钮节点挂父页面）；跨页面能力
 * （{@code miniapp-access}/{@code file-upload}）按稳定键直接播种，保证
 * {@code @FeatureApi} 首启就能绑定。角色授权按「页面 = 入口 + 默认全功能」迁移：
 * 勾了页面菜单就授该页全部功能，跨页面能力按语义默认授权，平台管理员全量授权。</p>
 *
 * <p>存量库每次启动按 {@code @FeatureApi} 声明的功能键幂等补绑 {@code sys_feature_api}；
 * 管理员在维护页解绑（软删）的绑定不会复活。</p>
 */
@Slf4j
@Component
@Order(100)
public class FeatureBootstrap implements ApplicationRunner {

    private static final String TYPE_MENU = "menu";
    private static final String PORTAL_ADMIN = "admin";
    private static final String FEATURE_PAGE_CODE = "system_features";
    private static final String FEATURE_MANAGE_KEY = "feature-manage";
    private static final String FEATURE_CONTROLLER = "com.cornerstone.core.system.controller.SystemFeatureController";
    private static final String PLATFORM_ADMIN = "PLATFORM_ADMIN";
    /** 文件上传能力键：上传入口遍布业务页，默认授给全部角色，漏授就是整站上传 403 */
    private static final String FILE_UPLOAD_KEY = "file-upload";
    /** 小程序访问能力键：默认授给持有非管理端菜单的角色（小程序两端角色） */
    private static final String MINIAPP_ACCESS_KEY = "miniapp-access";

    /**
     * 跨页面能力（不属于任何业务页面，挂在隐藏页「系统能力」）的稳定键与中文名。
     * 播种时直接按稳定键建档（旧版经由按钮节点权限码迁移，权限码退役后改为直种）。
     */
    static final Map<String, String> CAPABILITY_FEATURES = new LinkedHashMap<>();

    static {
        CAPABILITY_FEATURES.put("miniapp-access", "小程序端访问");
        CAPABILITY_FEATURES.put("file-upload", "文件上传");
        CAPABILITY_FEATURES.put("sensitive-reveal", "敏感字段查看明文");
    }

    private final SystemFeatureMapper featureMapper;
    private final SystemFeatureApiMapper featureApiMapper;
    private final SystemRoleFeatureMapper roleFeatureMapper;
    private final SystemMenuMapper menuMapper;
    private final SystemRoleMenuMapper roleMenuMapper;
    private final RoleMapper roleMapper;
    private final FeatureEndpointCatalog endpointCatalog;
    private final FeaturePermissionCache permissionCache;
    private final List<ActionCatalogContributor> contributors;
    private final TransactionTemplate transactionTemplate;

    public FeatureBootstrap(SystemFeatureMapper featureMapper,
                            SystemFeatureApiMapper featureApiMapper,
                            SystemRoleFeatureMapper roleFeatureMapper,
                            SystemMenuMapper menuMapper,
                            SystemRoleMenuMapper roleMenuMapper,
                            RoleMapper roleMapper,
                            FeatureEndpointCatalog endpointCatalog,
                            FeaturePermissionCache permissionCache,
                            List<ActionCatalogContributor> contributors,
                            TransactionTemplate transactionTemplate) {
        this.featureMapper = featureMapper;
        this.featureApiMapper = featureApiMapper;
        this.roleFeatureMapper = roleFeatureMapper;
        this.menuMapper = menuMapper;
        this.roleMenuMapper = roleMenuMapper;
        this.roleMapper = roleMapper;
        this.endpointCatalog = endpointCatalog;
        this.permissionCache = permissionCache;
        this.contributors = contributors;
        this.transactionTemplate = transactionTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        Long existing = featureMapper.selectCount(new LambdaQueryWrapper<SystemFeatureEntity>());
        if (existing != null && existing > 0) {
            // 存量库：播种只跑一次，但按 @FeatureApi 声明幂等补绑接口（管理员解绑过的不再复活）
            Integer patched = transactionTemplate.execute(status -> bindDeclaredEndpoints());
            permissionCache.refresh();
            if (patched != null && patched > 0) {
                log.info("页面功能绑定补齐：新增 {} 条接口绑定", patched);
            }
            return;
        }
        BootstrapResult result = transactionTemplate.execute(status -> bootstrap());
        if (result != null) {
            permissionCache.refresh();
            log.info("页面功能初始化完成：功能 {} 个，接口绑定 {} 条，角色授权 {} 条",
                result.featureCount(), result.apiCount(), result.roleGrantCount());
        }
    }

    private BootstrapResult bootstrap() {
        List<SystemMenuEntity> menus = menuMapper.selectList(new LambdaQueryWrapper<SystemMenuEntity>());
        Map<String, SystemMenuEntity> menuByCode = menus.stream()
            .collect(Collectors.toMap(SystemMenuEntity::getMenuCode, Function.identity(),
                (left, right) -> left, LinkedHashMap::new));
        Map<Long, SystemMenuEntity> menuById = menus.stream()
            .collect(Collectors.toMap(SystemMenuEntity::getId, Function.identity(),
                (left, right) -> left, HashMap::new));

        List<SystemFeatureEntity> features = new ArrayList<>();
        Set<String> usedKeys = new HashSet<>();

        // 1) 代码里登记的动作 → 功能。动作名和说明本身就是面向业务的中文，直接沿用。
        for (ActionCatalogContributor contributor : contributors) {
            if (contributor.actions() == null) {
                continue;
            }
            for (ActionDefinition definition : contributor.actions()) {
                if (definition.uiOnly()) {
                    continue;
                }
                SystemMenuEntity page = menuByCode.get(definition.pageMenuCode());
                if (page == null || !TYPE_MENU.equals(page.getMenuType())) {
                    continue;
                }
                String key = uniqueKey(definition.actionKey(), usedKeys);
                SystemFeatureEntity feature = feature(page, key, definition.label(),
                    definition.description(), definition.sensitive(),
                    definition.sortNo(), Boolean.FALSE);
                features.add(feature);
            }
        }

        // 2) 跨页面能力：不属于任何业务页面，按稳定键挂到隐藏页「系统能力」。
        //    @FeatureApi("miniapp-access"/"file-upload") 首启即可绑定，不再依赖二次启动补绑。
        SystemMenuEntity capabilityPage = menuByCode.get("system_capabilities");
        if (capabilityPage != null) {
            for (Map.Entry<String, String> entry : CAPABILITY_FEATURES.entrySet()) {
                if (usedKeys.add(entry.getKey())) {
                    features.add(feature(capabilityPage, entry.getKey(), entry.getValue(),
                        "跨页面能力（不属于任何业务页面，由系统能力页统一授权）",
                        Boolean.FALSE, 10, Boolean.TRUE));
                }
            }
        } else {
            log.warn("系统能力页未找到（system_capabilities），跳过跨页面能力播种");
        }

        // 3) 接口声明键兜底：动作与能力都没覆盖、但 @FeatureApi 声明了的功能键，按同名菜单节点
        //    补种（页面节点挂本页，按钮等子节点挂父页面）——「操作日志」等页面级功能和
        //    「组织架构维护」等旧按钮迁移来的维护功能都在此落地，缺了它们全新库首启绑不上接口。
        for (FeatureEndpointDescriptor descriptor : endpointCatalog.list()) {
            for (String key : descriptor.featureKeys()) {
                if (key == null || key.isBlank() || !usedKeys.add(key)) {
                    continue;
                }
                SystemMenuEntity node = menuByCode.get(key);
                if (node == null) {
                    continue;
                }
                SystemMenuEntity page = TYPE_MENU.equals(node.getMenuType())
                    ? node : pageOf(node, menuById);
                if (page == null) {
                    usedKeys.remove(key);
                    continue;
                }
                features.add(feature(page, key, node.getMenuName(),
                    "由接口声明的页面功能自动播种", Boolean.FALSE,
                    node.getSortNo() == null ? 0 : node.getSortNo(), Boolean.FALSE));
            }
        }

        // 4) 页面功能维护页自身：内置功能，绑定本控制器全部接口，防止新页开头没有可授权功能
        SystemMenuEntity featurePage = menuByCode.get(FEATURE_PAGE_CODE);
        if (featurePage != null && usedKeys.add(FEATURE_MANAGE_KEY)) {
            features.add(feature(featurePage, FEATURE_MANAGE_KEY, "维护页面功能",
                "维护页面功能与接口绑定（内置功能，不允许删除）", Boolean.TRUE, 10, Boolean.TRUE));
        }

        // 入库（MyBatis-Plus 回填雪花 ID）
        for (SystemFeatureEntity feature : features) {
            feature.setDeleted(Boolean.FALSE);
            featureMapper.insert(feature);
        }

        Map<String, Long> featureIdByKey = new HashMap<>();
        for (SystemFeatureEntity feature : features) {
            featureIdByKey.putIfAbsent(feature.getFeatureKey(), feature.getId());
        }
        Long featureManageId = featureIdByKey.get(FEATURE_MANAGE_KEY);

        // 5) 存量接口：按 @FeatureApi 声明绑定到功能；维护页接口绑到内置功能。
        int apiCount = bindExistingEndpoints(featureIdByKey, featureManageId);

        // 6) 角色授权迁移：页面 = 入口 + 默认全功能——角色勾了某页面菜单，就把该页全部功能授给它；
        //    平台管理员全量授权。功能键与页面菜单码同源（菜单码风格键如 system_workbenches_manage），
        //    动作键风格的功能则挂在本页下随页面整批授出。
        Set<Long> allFeatureIds = features.stream()
            .map(SystemFeatureEntity::getId)
            .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<Long, SystemMenuEntity> pageByMenuId = menus.stream()
            .filter(menu -> TYPE_MENU.equals(menu.getMenuType()))
            .collect(Collectors.toMap(SystemMenuEntity::getId, Function.identity(),
                (left, right) -> left));
        // 功能归属页 → 该页全部功能 ID
        Map<Long, List<Long>> featureIdsByPage = new HashMap<>();
        for (SystemFeatureEntity feature : features) {
            featureIdsByPage.computeIfAbsent(feature.getPageMenuId(), key -> new ArrayList<>())
                .add(feature.getId());
        }
        List<SystemRoleMenuEntity> grantRows = roleMenuMapper.selectList(
            new LambdaQueryWrapper<SystemRoleMenuEntity>());
        Set<String> insertedGrants = new LinkedHashSet<>();
        int roleGrantCount = 0;
        for (SystemRoleMenuEntity grant : grantRows) {
            SystemMenuEntity page = pageByMenuId.get(grant.getMenuId());
            if (page == null) {
                continue;
            }
            for (Long featureId : featureIdsByPage.getOrDefault(page.getId(), List.of())) {
                if (insertedGrants.add(grant.getRoleId() + "|" + featureId)) {
                    SystemRoleFeatureEntity relation = new SystemRoleFeatureEntity();
                    relation.setRoleId(grant.getRoleId());
                    relation.setFeatureId(featureId);
                    relation.setDeleted(Boolean.FALSE);
                    roleFeatureMapper.insert(relation);
                    roleGrantCount++;
                }
            }
        }
        // 跨页面能力默认授权（存量库由历史迁移保证，全新库在此补齐，之后新建的角色按需勾选）：
        // file-upload 授给全部角色——上传入口遍布业务页，漏授就是整站上传 403；
        // miniapp-access 授给持有非管理端菜单的角色（小程序两端角色）。
        Long fileUploadId = featureIdByKey.get(FILE_UPLOAD_KEY);
        Long miniappAccessId = featureIdByKey.get(MINIAPP_ACCESS_KEY);
        if (fileUploadId != null || miniappAccessId != null) {
            Set<Long> miniappRoleIds = new HashSet<>();
            for (SystemRoleMenuEntity grant : grantRows) {
                SystemMenuEntity menu = menuById.get(grant.getMenuId());
                if (menu != null && !PORTAL_ADMIN.equals(menu.getPortal())) {
                    miniappRoleIds.add(grant.getRoleId());
                }
            }
            for (RoleEntity role : roleMapper.selectList(new LambdaQueryWrapper<RoleEntity>())) {
                if (fileUploadId != null && insertedGrants.add(role.getId() + "|" + fileUploadId)) {
                    roleFeatureMapper.insert(grant(role.getId(), fileUploadId));
                    roleGrantCount++;
                }
                if (miniappAccessId != null && miniappRoleIds.contains(role.getId())
                        && insertedGrants.add(role.getId() + "|" + miniappAccessId)) {
                    roleFeatureMapper.insert(grant(role.getId(), miniappAccessId));
                    roleGrantCount++;
                }
            }
        }
        roleGrantCount += grantAdminFeatures(allFeatureIds, insertedGrants);
        return new BootstrapResult(features.size(), apiCount, roleGrantCount);
    }

    private SystemRoleFeatureEntity grant(Long roleId, Long featureId) {
        SystemRoleFeatureEntity relation = new SystemRoleFeatureEntity();
        relation.setRoleId(roleId);
        relation.setFeatureId(featureId);
        relation.setDeleted(Boolean.FALSE);
        return relation;
    }

    /**
     * 沿 parent_id 找到节点所属的页面节点（menu 类型）。找不到（脏数据）返回 null，
     * 调用方跳过该功能，不让一条坏数据中断整个播种。
     */
    private SystemMenuEntity pageOf(SystemMenuEntity menu, Map<Long, SystemMenuEntity> menuById) {
        SystemMenuEntity current = menu;
        Set<Long> visited = new HashSet<>();
        while (current.getParentId() != null && visited.add(current.getId())) {
            SystemMenuEntity parent = menuById.get(current.getParentId());
            if (parent == null) {
                return null;
            }
            if (TYPE_MENU.equals(parent.getMenuType())) {
                return parent;
            }
            current = parent;
        }
        return null;
    }

    /**
     * 平台管理员角色全量授功能。返回实际插入的授权行数（insertedGrants 同时去重，避免与页面迁移重复）。
     */
    private int grantAdminFeatures(Set<Long> allFeatureIds, Set<String> insertedGrants) {
        int count = 0;
        List<RoleEntity> roles = roleMapper.selectList(
            new LambdaQueryWrapper<RoleEntity>()
                .eq(RoleEntity::getRoleCode, PLATFORM_ADMIN));
        for (RoleEntity role : roles) {
            for (Long featureId : allFeatureIds) {
                if (insertedGrants.add(role.getId() + "|" + featureId)) {
                    SystemRoleFeatureEntity relation = new SystemRoleFeatureEntity();
                    relation.setRoleId(role.getId());
                    relation.setFeatureId(featureId);
                    relation.setDeleted(Boolean.FALSE);
                    roleFeatureMapper.insert(relation);
                    count++;
                }
            }
        }
        return count;
    }

    private int bindExistingEndpoints(Map<String, Long> featureIdByKey, Long featureManageId) {
        int count = 0;
        Set<String> inserted = new HashSet<>();
        for (FeatureEndpointDescriptor descriptor : endpointCatalog.list()) {
            List<Long> targetIds = new ArrayList<>();
            if (FEATURE_CONTROLLER.equals(descriptor.controllerClass())) {
                if (featureManageId != null) {
                    targetIds.add(featureManageId);
                }
            } else {
                for (String key : descriptor.featureKeys()) {
                    Long featureId = featureIdByKey.get(key);
                    if (featureId == null) {
                        log.warn("接口声明的功能键不存在，跳过绑定：{} -> {}（请在「页面功能」中确认键名）",
                            descriptor.handlerKey(), key);
                        continue;
                    }
                    targetIds.add(featureId);
                }
            }
            for (Long featureId : targetIds) {
                if (!inserted.add(featureId + "|" + descriptor.handlerKey())) {
                    continue;
                }
                SystemFeatureApiEntity api = new SystemFeatureApiEntity();
                api.setFeatureId(featureId);
                api.setHandlerKey(descriptor.handlerKey());
                api.setResourceCode("");
                api.setDeleted(Boolean.FALSE);
                featureApiMapper.insert(api);
                count++;
            }
        }
        return count;
    }

    /**
     * 存量库启动时的幂等补绑：按接口声明的功能键（@FeatureApi）补齐 {@code sys_feature_api}。
     * 键一律查 {@code sys_feature} 已有行解析——播种块在表非空时短路，且历史撞键可能加过
     * "-2" 后缀，内存推导不可靠。软删（deleted=1）视为管理员主动解绑，不复活。
     * 返回本次新增的绑定行数。
     */
    private int bindDeclaredEndpoints() {
        List<SystemFeatureEntity> features = featureMapper.selectList(
            new LambdaQueryWrapper<SystemFeatureEntity>());
        Map<String, Long> featureIdByKey = new HashMap<>();
        for (SystemFeatureEntity feature : features) {
            featureIdByKey.putIfAbsent(feature.getFeatureKey(), feature.getId());
        }
        // 含软删的全部历史行：出现过即视为"曾经绑定过"，补绑时跳过
        Set<String> everBound = featureApiMapper.selectList(new LambdaQueryWrapper<SystemFeatureApiEntity>())
            .stream()
            .map(api -> api.getFeatureId() + "|" + api.getHandlerKey()
                + "|" + (api.getResourceCode() == null ? "" : api.getResourceCode().trim()))
            .collect(Collectors.toCollection(HashSet::new));
        Long featureManageId = featureIdByKey.get(FEATURE_MANAGE_KEY);
        int count = 0;
        for (FeatureEndpointDescriptor descriptor : endpointCatalog.list()) {
            List<Long> targetIds = new ArrayList<>();
            if (FEATURE_CONTROLLER.equals(descriptor.controllerClass())) {
                if (featureManageId != null) {
                    targetIds.add(featureManageId);
                }
            } else {
                for (String key : descriptor.featureKeys()) {
                    Long featureId = featureIdByKey.get(key);
                    if (featureId == null) {
                        log.warn("接口声明的功能键不存在，跳过绑定：{} -> {}（请在「页面功能」中确认键名）",
                            descriptor.handlerKey(), key);
                        continue;
                    }
                    targetIds.add(featureId);
                }
            }
            for (Long featureId : targetIds) {
                String identity = featureId + "|" + descriptor.handlerKey() + "|";
                if (everBound.contains(identity)) {
                    continue;
                }
                SystemFeatureApiEntity api = new SystemFeatureApiEntity();
                api.setFeatureId(featureId);
                api.setHandlerKey(descriptor.handlerKey());
                api.setResourceCode("");
                api.setDeleted(Boolean.FALSE);
                featureApiMapper.insert(api);
                everBound.add(identity);
                count++;
            }
        }
        return count;
    }

    private SystemFeatureEntity feature(SystemMenuEntity page, String key, String name,
                                        String description, Boolean sensitive,
                                        Integer sortNo, Boolean builtIn) {
        SystemFeatureEntity feature = new SystemFeatureEntity();
        feature.setPageMenuId(page.getId());
        feature.setFeatureKey(key);
        feature.setFeatureName(name);
        feature.setDescription(trimToNull(description));
        feature.setSensitiveFlag(Boolean.TRUE.equals(sensitive));
        feature.setBuiltIn(Boolean.TRUE.equals(builtIn));
        feature.setSortNo(sortNo == null ? 0 : sortNo);
        feature.setStatus(CommonStatus.ACTIVE);
        return feature;
    }

    private String uniqueKey(String raw, Set<String> usedKeys) {
        String base = raw == null || raw.isBlank() ? "feature" : raw.trim();
        String key = base;
        int suffix = 2;
        while (!usedKeys.add(key)) {
            key = base + "-" + suffix++;
        }
        return key;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private record BootstrapResult(int featureCount, int apiCount, int roleGrantCount) {
    }
}
