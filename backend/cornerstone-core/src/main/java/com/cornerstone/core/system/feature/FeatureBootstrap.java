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
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 页面功能引导：把存量「权限码/菜单节点/按钮授权」迁移成页面功能，并按接口声明维护绑定。
 *
 * <p>{@code sys_feature} 为空时一次性播种（一个事务，失败不留半套数据）：
 * 代码登记的动作（ActionCatalogContributor）变成功能并保留旧权限码用于派生前端按钮权限；
 * 角色原有 CSV 权限码 + 已授权菜单节点权限码 → sys_role_feature；
 * 未登记到菜单的权限码（如 miniapp:access）也生成功能，保证小程序端不丢权。</p>
 *
 * <p>存量库每次启动按 {@code @FeatureApi} 声明的功能键幂等补绑 {@code sys_feature_api}
 * （尚未标注的接口过渡期退回旧权限码匹配）；管理员在维护页解绑（软删）的绑定不会复活。</p>
 */
@Slf4j
@Component
@Order(100)
public class FeatureBootstrap implements ApplicationRunner {

    private static final String PORTAL_ADMIN = "admin";
    private static final String TYPE_MENU = "menu";
    private static final String FEATURE_PAGE_CODE = "system_features";
    private static final String FEATURE_MANAGE_KEY = "feature-manage";
    private static final String FEATURE_CONTROLLER = "com.cornerstone.core.system.controller.SystemFeatureController";
    private static final String PLATFORM_ADMIN = "PLATFORM_ADMIN";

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
        Set<String> actionCoveredCodes = new HashSet<>();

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
                    definition.description(), definition.permissionCode(), definition.sensitive(),
                    definition.sortNo(), Boolean.FALSE);
                features.add(feature);
                if (definition.permissionCode() != null && !definition.permissionCode().isBlank()) {
                    actionCoveredCodes.add(definition.permissionCode());
                }
            }
        }

        // 2) 菜单节点上有、但动作目录没覆盖的权限码 → 按节点补功能（页面节点本身 / 按钮节点都算）
        for (SystemMenuEntity menu : menus) {
            String code = trimToNull(menu.getPermissionCode());
            if (code == null || actionCoveredCodes.contains(code)) {
                continue;
            }
            SystemMenuEntity page = pageOf(menu, menuById);
            if (page == null) {
                continue;
            }
            String key = uniqueKey(menu.getMenuCode(), usedKeys);
            features.add(feature(page, key, menu.getMenuName(),
                "由旧菜单节点自动迁移的访问/操作功能", code, Boolean.FALSE,
                menu.getSortNo() == null ? 0 : menu.getSortNo(), Boolean.FALSE));
        }

        // 3) 页面功能维护页自身：内置功能，绑定本控制器全部接口，防止新页开头没有可授权功能
        SystemMenuEntity featurePage = menuByCode.get(FEATURE_PAGE_CODE);
        if (featurePage != null && usedKeys.add(FEATURE_MANAGE_KEY)) {
            features.add(feature(featurePage, FEATURE_MANAGE_KEY, "维护页面功能",
                "维护页面功能与接口绑定（内置功能，不允许删除）", null, Boolean.TRUE, 10, Boolean.TRUE));
        }

        // 4) 角色 CSV 与接口注解里仍未被覆盖的旧权限码 → 兜底功能，保证升级后不丢权。
        Set<String> knownCodes = features.stream()
            .map(SystemFeatureEntity::getLegacyPermissionCode)
            .filter(code -> code != null && !code.isBlank())
            .collect(Collectors.toCollection(LinkedHashSet::new));
        Set<String> orphanCodes = new LinkedHashSet<>();
        List<RoleEntity> roles = roleMapper.selectList(new LambdaQueryWrapper<RoleEntity>());
        for (RoleEntity role : roles) {
            orphanCodes.addAll(splitCodes(role.getPermissionCodes()));
        }
        for (FeatureEndpointDescriptor descriptor : endpointCatalog.list()) {
            for (String code : descriptor.legacyPermissionCodes()) {
                orphanCodes.add(code);
            }
        }
        orphanCodes.removeAll(knownCodes);
        SystemMenuEntity fallbackPage = featurePage == null
            ? menuByCode.values().stream()
                .filter(menu -> TYPE_MENU.equals(menu.getMenuType()))
                .findFirst().orElse(null)
            : featurePage;
        if (fallbackPage != null) {
            for (String code : orphanCodes) {
                features.add(feature(fallbackPage, "legacy-" + UUID.randomUUID().toString()
                        .replace("-", "").substring(0, 12), legacyFeatureName(code),
                    "由角色原有预设权限自动迁移；如不再使用请在角色授权中取消", code,
                    Boolean.FALSE, 900, Boolean.FALSE));
            }
        } else {
            log.warn("页面功能引导：没有可用于挂载历史权限的页面节点，跳过 {} 个孤立权限码", orphanCodes.size());
        }

        // 入库（MyBatis-Plus 回填雪花 ID）
        for (SystemFeatureEntity feature : features) {
            feature.setDeleted(Boolean.FALSE);
            featureMapper.insert(feature);
        }

        Map<String, List<Long>> featureIdsByCode = new HashMap<>();
        Map<String, Long> featureIdByKey = new HashMap<>();
        for (SystemFeatureEntity feature : features) {
            featureIdByKey.putIfAbsent(feature.getFeatureKey(), feature.getId());
            String code = feature.getLegacyPermissionCode();
            if (code != null && !code.isBlank()) {
                featureIdsByCode.computeIfAbsent(code, key -> new ArrayList<>()).add(feature.getId());
            }
        }
        Long featureManageId = features.stream()
            .filter(feature -> FEATURE_MANAGE_KEY.equals(feature.getFeatureKey()))
            .map(SystemFeatureEntity::getId)
            .findFirst().orElse(null);

        // 5) 存量接口：按声明绑定到功能（@FeatureApi 优先，旧权限码兜底）；维护页接口绑到内置功能。
        int apiCount = bindExistingEndpoints(featureIdsByCode, featureIdByKey, featureManageId);

        // 6) 角色授权迁移：CSV 码 + 已授权菜单节点码 → 功能授权；平台管理员全量授权。
        Set<Long> allFeatureIds = features.stream()
            .map(SystemFeatureEntity::getId)
            .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<Long, List<Long>> menuIdsByRole = roleMenuMapper.selectList(
                new LambdaQueryWrapper<SystemRoleMenuEntity>())
            .stream()
            .collect(Collectors.groupingBy(SystemRoleMenuEntity::getRoleId,
                Collectors.mapping(SystemRoleMenuEntity::getMenuId, Collectors.toList())));
        Map<Long, String> menuPermissionCodeById = menus.stream()
            .filter(menu -> menu.getPermissionCode() != null && !menu.getPermissionCode().isBlank())
            .collect(Collectors.toMap(SystemMenuEntity::getId, SystemMenuEntity::getPermissionCode,
                (left, right) -> left));
        int roleGrantCount = 0;
        for (RoleEntity role : roles) {
            Set<Long> grantFeatureIds = new LinkedHashSet<>();
            if (PLATFORM_ADMIN.equalsIgnoreCase(role.getRoleCode())) {
                grantFeatureIds.addAll(allFeatureIds);
            } else {
                Set<String> codes = new LinkedHashSet<>(splitCodes(role.getPermissionCodes()));
                for (Long menuId : menuIdsByRole.getOrDefault(role.getId(), List.of())) {
                    String code = menuPermissionCodeById.get(menuId);
                    if (code != null) {
                        codes.add(code);
                    }
                }
                for (String code : codes) {
                    grantFeatureIds.addAll(featureIdsByCode.getOrDefault(code, List.of()));
                }
            }
            for (Long featureId : grantFeatureIds) {
                SystemRoleFeatureEntity relation = new SystemRoleFeatureEntity();
                relation.setRoleId(role.getId());
                relation.setFeatureId(featureId);
                relation.setDeleted(Boolean.FALSE);
                roleFeatureMapper.insert(relation);
                roleGrantCount++;
            }
        }
        return new BootstrapResult(features.size(), apiCount, roleGrantCount);
    }

    private int bindExistingEndpoints(Map<String, List<Long>> featureIdsByCode,
                                      Map<String, Long> featureIdByKey, Long featureManageId) {
        int count = 0;
        Set<String> inserted = new HashSet<>();
        for (FeatureEndpointDescriptor descriptor : endpointCatalog.list()) {
            List<Long> targetIds = new ArrayList<>();
            if (FEATURE_CONTROLLER.equals(descriptor.controllerClass())) {
                if (featureManageId != null) {
                    targetIds.add(featureManageId);
                }
            } else {
                // 新声明（@FeatureApi）优先按键绑定；尚未迁移的接口退回旧权限码匹配
                for (String key : descriptor.featureKeys()) {
                    Long featureId = featureIdByKey.get(key);
                    if (featureId == null) {
                        log.warn("接口声明的功能键不存在，跳过绑定：{} -> {}（请在「页面功能」中确认键名）",
                            descriptor.handlerKey(), key);
                        continue;
                    }
                    targetIds.add(featureId);
                }
                if (targetIds.isEmpty()) {
                    for (String code : descriptor.legacyPermissionCodes()) {
                        targetIds.addAll(featureIdsByCode.getOrDefault(code, List.of()));
                    }
                }
            }            for (Long featureId : targetIds) {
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
     * 存量库启动时的幂等补绑：按接口声明的功能键（@FeatureApi，过渡期含旧权限码注解）
     * 补齐 {@code sys_feature_api}。键一律查 {@code sys_feature} 已有行解析——播种块在表非空时
     * 短路，且历史撞键可能加过 "-2" 后缀，内存推导不可靠。软删（deleted=1）视为管理员主动
     * 解绑，不复活。返回本次新增的绑定行数。
     */
    private int bindDeclaredEndpoints() {
        List<SystemFeatureEntity> features = featureMapper.selectList(
            new LambdaQueryWrapper<SystemFeatureEntity>());
        Map<String, Long> featureIdByKey = new HashMap<>();
        Map<String, List<Long>> featureIdsByLegacyCode = new HashMap<>();
        for (SystemFeatureEntity feature : features) {
            featureIdByKey.putIfAbsent(feature.getFeatureKey(), feature.getId());
            String code = feature.getLegacyPermissionCode();
            if (code != null && !code.isBlank()) {
                featureIdsByLegacyCode.computeIfAbsent(code, key -> new ArrayList<>()).add(feature.getId());
            }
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
                // 尚未标注 @FeatureApi 的接口过渡期仍按旧权限码补绑
                if (targetIds.isEmpty()) {
                    for (String code : descriptor.legacyPermissionCodes()) {
                        targetIds.addAll(featureIdsByLegacyCode.getOrDefault(code, List.of()));
                    }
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
                                        String description, String legacyCode, Boolean sensitive,
                                        Integer sortNo, Boolean builtIn) {
        SystemFeatureEntity feature = new SystemFeatureEntity();
        feature.setPageMenuId(page.getId());
        feature.setFeatureKey(key);
        feature.setFeatureName(name);
        feature.setDescription(trimToNull(description));
        feature.setLegacyPermissionCode(trimToNull(legacyCode));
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

    private SystemMenuEntity pageOf(SystemMenuEntity menu, Map<Long, SystemMenuEntity> menuById) {
        SystemMenuEntity current = menu;
        Set<Long> visited = new HashSet<>();
        while (current != null && visited.add(current.getId())) {
            if (TYPE_MENU.equals(current.getMenuType())) {
                return current;
            }
            current = current.getParentId() == null ? null : menuById.get(current.getParentId());
        }
        return null;
    }

    private String legacyFeatureName(String code) {
        if ("miniapp:access".equals(code)) {
            return "小程序端访问";
        }
        return "历史权限（待迁移）";
    }

    private List<String> splitCodes(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return java.util.Arrays.stream(raw.split(","))
            .map(String::trim)
            .filter(value -> !value.isBlank())
            .toList();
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