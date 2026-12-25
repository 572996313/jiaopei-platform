package com.cornerstone.core.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.cornerstone.core.auth.annotation.RequiresPermission;
import com.cornerstone.core.auth.domain.RoleEntity;
import com.cornerstone.core.auth.mapper.RoleMapper;
import com.cornerstone.core.common.status.CommonStatus;
import com.cornerstone.core.system.domain.SystemFeatureApiEntity;
import com.cornerstone.core.system.domain.SystemFeatureEntity;
import com.cornerstone.core.system.domain.SystemMenuEntity;
import com.cornerstone.core.system.domain.SystemRoleFeatureEntity;
import com.cornerstone.core.system.domain.SystemRoleMenuEntity;
import com.cornerstone.core.system.domain.entity.ListConfigEntity;
import com.cornerstone.core.system.dto.FeatureOverviewViews.FeatureBoundApiView;
import com.cornerstone.core.system.dto.FeatureOverviewViews.FeatureOverviewItemView;
import com.cornerstone.core.system.dto.FeatureOverviewViews.FeatureOverviewView;
import com.cornerstone.core.system.dto.FeatureOverviewViews.FeatureRoleRefView;
import com.cornerstone.core.system.dto.FeatureOverviewViews.UnboundWriteApiView;
import com.cornerstone.core.system.dto.PermissionConfigButtonRefView;
import com.cornerstone.core.system.dto.PermissionEndpointInfoView;
import com.cornerstone.core.system.dto.PermissionMenuNodeRefView;
import com.cornerstone.core.system.dto.PermissionOptionView;
import com.cornerstone.core.system.dto.PermissionOverviewView;
import com.cornerstone.core.system.dto.PermissionRoleRefView;
import com.cornerstone.core.system.dto.PermissionUsageView;
import com.cornerstone.core.system.dto.UnregisteredPermissionView;
import com.cornerstone.core.system.feature.FeatureEndpointCatalog;
import com.cornerstone.core.system.feature.FeatureEndpointDescriptor;
import com.cornerstone.core.system.mapper.ListConfigMapper;
import com.cornerstone.core.system.mapper.SystemFeatureApiMapper;
import com.cornerstone.core.system.mapper.SystemFeatureMapper;
import com.cornerstone.core.system.mapper.SystemMenuMapper;
import com.cornerstone.core.system.mapper.SystemRoleFeatureMapper;
import com.cornerstone.core.system.mapper.SystemRoleMenuMapper;
import com.cornerstone.core.system.service.PermissionOverviewService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.stereotype.Service;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.condition.PathPatternsRequestCondition;
import org.springframework.web.servlet.mvc.condition.RequestMethodsRequestCondition;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;

@Service
public class PermissionOverviewServiceImpl implements PermissionOverviewService {

    private final RequestMappingHandlerMapping handlerMapping;
    private final RoleMapper roleMapper;
    private final SystemMenuMapper systemMenuMapper;
    private final SystemRoleMenuMapper systemRoleMenuMapper;
    private final SystemRoleFeatureMapper systemRoleFeatureMapper;
    private final SystemFeatureMapper systemFeatureMapper;
    private final SystemFeatureApiMapper featureApiMapper;
    private final FeatureEndpointCatalog endpointCatalog;
    private final ListConfigMapper listConfigMapper;
    private final ObjectMapper objectMapper;

    /**
     * 注解扫描结果缓存。懒初始化:首次请求时执行,
     * 避免容器启动早期 RequestMappingHandlerMapping 尚未完成 handler 注册的时序问题。
     */
    private volatile Map<String, List<PermissionEndpointInfoView>> registryCache;

    public PermissionOverviewServiceImpl(RequestMappingHandlerMapping handlerMapping,
                                         RoleMapper roleMapper,
                                         SystemMenuMapper systemMenuMapper,
                                         SystemRoleMenuMapper systemRoleMenuMapper,
                                         SystemRoleFeatureMapper systemRoleFeatureMapper,
                                         SystemFeatureMapper systemFeatureMapper,
                                         SystemFeatureApiMapper featureApiMapper,
                                         FeatureEndpointCatalog endpointCatalog,
                                         ListConfigMapper listConfigMapper,
                                         ObjectMapper objectMapper) {
        this.handlerMapping = handlerMapping;
        this.roleMapper = roleMapper;
        this.systemMenuMapper = systemMenuMapper;
        this.systemRoleMenuMapper = systemRoleMenuMapper;
        this.systemRoleFeatureMapper = systemRoleFeatureMapper;
        this.systemFeatureMapper = systemFeatureMapper;
        this.featureApiMapper = featureApiMapper;
        this.endpointCatalog = endpointCatalog;
        this.listConfigMapper = listConfigMapper;
        this.objectMapper = objectMapper;
    }

    @Override
    public PermissionOverviewView overview() {
        Map<String, List<PermissionEndpointInfoView>> registry = scanRegistry();

        List<SystemMenuEntity> permissionMenus = systemMenuMapper.selectList(new LambdaQueryWrapper<SystemMenuEntity>()
            .isNotNull(SystemMenuEntity::getPermissionCode)
            .ne(SystemMenuEntity::getPermissionCode, ""));
        Map<String, List<PermissionMenuNodeRefView>> menuNodesByCode = permissionMenus.stream()
            .collect(Collectors.groupingBy(SystemMenuEntity::getPermissionCode,
                Collectors.mapping(this::toMenuRef, Collectors.toList())));

        Map<String, List<PermissionRoleRefView>> rolesByCode = buildRoleOwnership(activeRoles(), permissionMenus);

        Map<String, List<PermissionConfigButtonRefView>> buttonsByCode = buildConfigButtonUsage();

        // 以注解注册表为权威源组装已登记权限码
        List<PermissionUsageView> permissions = new ArrayList<>();
        for (Map.Entry<String, List<PermissionEndpointInfoView>> entry : registry.entrySet()) {
            String code = entry.getKey();
            List<PermissionEndpointInfoView> endpoints = entry.getValue();
            permissions.add(new PermissionUsageView(
                code,
                endpoints,
                rolesByCode.getOrDefault(code, List.of()),
                menuNodesByCode.getOrDefault(code, List.of()),
                buttonsByCode.getOrDefault(code, List.of())
            ));
        }
        permissions.sort(Comparator.comparing(PermissionUsageView::code));

        // 未登记码:被菜单节点/角色/按钮配置引用,但后端没有任何接口使用
        Set<String> allReferencedCodes = new TreeSet<>();
        allReferencedCodes.addAll(menuNodesByCode.keySet());
        allReferencedCodes.addAll(rolesByCode.keySet());
        allReferencedCodes.addAll(buttonsByCode.keySet());
        List<UnregisteredPermissionView> unregistered = allReferencedCodes.stream()
            .filter(code -> !registry.containsKey(code))
            .map(code -> new UnregisteredPermissionView(
                code,
                rolesByCode.getOrDefault(code, List.of()),
                menuNodesByCode.getOrDefault(code, List.of()),
                buttonsByCode.getOrDefault(code, List.of())))
            .toList();

        return new PermissionOverviewView(permissions, unregistered);
    }

    /**
     * 功能视角总览：页面 → 功能 → 接口/角色。旧权限码只作过渡信息展示，
     * 未绑定任何功能的写接口单独列为配置缺口。
     */
    @Override
    public FeatureOverviewView featureOverview() {
        List<SystemMenuEntity> menus = systemMenuMapper.selectList(
            new LambdaQueryWrapper<SystemMenuEntity>().eq(SystemMenuEntity::getPortal, "admin"));
        Map<Long, SystemMenuEntity> menuById = menus.stream()
            .collect(Collectors.toMap(SystemMenuEntity::getId, menu -> menu, (left, right) -> left));
        Map<String, FeatureEndpointDescriptor> descriptorByKey = new HashMap<>();
        for (FeatureEndpointDescriptor descriptor : endpointCatalog.list()) {
            descriptorByKey.put(descriptor.handlerKey(), descriptor);
        }

        List<SystemFeatureEntity> features = systemFeatureMapper.selectList(
            new LambdaQueryWrapper<SystemFeatureEntity>());
        Map<Long, Integer> sortNoByFeatureId = features.stream()
            .collect(Collectors.toMap(SystemFeatureEntity::getId,
                feature -> feature.getSortNo() == null ? 0 : feature.getSortNo(), (left, right) -> left));
        List<SystemFeatureApiEntity> apiRows = featureApiMapper.selectList(
            new LambdaQueryWrapper<SystemFeatureApiEntity>());
        Map<Long, List<SystemFeatureApiEntity>> apiRowsByFeature = apiRows.stream()
            .collect(Collectors.groupingBy(SystemFeatureApiEntity::getFeatureId));
        Set<String> boundHandlerKeys = apiRows.stream()
            .filter(row -> row.getResourceCode() == null || row.getResourceCode().isBlank())
            .map(SystemFeatureApiEntity::getHandlerKey)
            .collect(Collectors.toSet());
        Map<Long, List<Long>> roleIdsByFeature = systemRoleFeatureMapper.selectList(
                new LambdaQueryWrapper<SystemRoleFeatureEntity>())
            .stream()
            .collect(Collectors.groupingBy(SystemRoleFeatureEntity::getFeatureId,
                Collectors.mapping(SystemRoleFeatureEntity::getRoleId, Collectors.toList())));
        Map<Long, RoleEntity> activeRoleById = activeRoles().stream()
            .collect(Collectors.toMap(RoleEntity::getId, role -> role, (left, right) -> left));

        List<FeatureOverviewItemView> items = new ArrayList<>();
        int boundApiCount = 0;
        for (SystemFeatureEntity feature : features) {
            List<FeatureBoundApiView> apis = boundApis(
                apiRowsByFeature.getOrDefault(feature.getId(), List.of()), descriptorByKey);
            boundApiCount += apis.size();
            SystemMenuEntity page = feature.getPageMenuId() == null
                ? null : menuById.get(feature.getPageMenuId());
            SystemMenuEntity group = page == null ? null : rootOf(page, menuById);
            List<FeatureRoleRefView> roles = roleIdsByFeature.getOrDefault(feature.getId(), List.of())
                .stream()
                .map(activeRoleById::get)
                .filter(role -> role != null)
                .sorted(Comparator.comparing(RoleEntity::getRoleCode))
                .map(role -> new FeatureRoleRefView(role.getId(), role.getRoleCode(), role.getRoleName()))
                .toList();
            items.add(new FeatureOverviewItemView(
                page == null ? null : page.getId(),
                page == null ? null : page.getMenuCode(),
                page == null ? "未挂页面" : page.getMenuName(),
                group == null ? null : group.getMenuName(),
                page == null ? null : page.getVisible(),
                feature.getId(),
                feature.getFeatureKey(),
                feature.getFeatureName(),
                feature.getDescription(),
                feature.getBuiltIn(),
                feature.getSensitiveFlag(),
                feature.getStatus(),
                feature.getLegacyPermissionCode(),
                apis.size(),
                apis,
                roles));
        }
        items.sort(Comparator
            .comparingInt((FeatureOverviewItemView item) -> sortNoOf(groupOf(item, menuById)))
            .thenComparing(item -> nullSafe(item.groupName()))
            .thenComparingInt(item -> sortNoOf(pageOf(item, menuById)))
            .thenComparing(item -> nullSafe(item.menuCode()))
            .thenComparingInt(item -> sortNoByFeatureId.getOrDefault(item.featureId(), 0))
            .thenComparing(item -> nullSafe(item.featureKey())));

        List<UnboundWriteApiView> unboundWrites = endpointCatalog.list().stream()
            .filter(FeatureEndpointDescriptor::write)
            .filter(descriptor -> !boundHandlerKeys.contains(descriptor.handlerKey()))
            .map(descriptor -> new UnboundWriteApiView(
                descriptor.handlerKey(), descriptor.httpMethod(), descriptor.path(),
                descriptor.summary(), descriptor.moduleLabel(), descriptor.legacyPermissionCode()))
            .sorted(Comparator.comparing(item -> nullSafe(item.path())))
            .toList();

        Set<Long> pagesWithFeatures = items.stream()
            .map(FeatureOverviewItemView::pageMenuId)
            .filter(id -> id != null)
            .collect(Collectors.toSet());
        return new FeatureOverviewView(
            pagesWithFeatures.size(),
            features.size(),
            boundApiCount,
            unboundWrites.size(),
            roleIdsByFeature.values().stream().mapToInt(List::size).sum(),
            items,
            unboundWrites);
    }

    private List<FeatureBoundApiView> boundApis(List<SystemFeatureApiEntity> rows,
                                                Map<String, FeatureEndpointDescriptor> descriptorByKey) {
        List<FeatureBoundApiView> result = new ArrayList<>();
        Set<String> resourceCodes = new java.util.LinkedHashSet<>();
        Set<String> seenHandlers = new HashSet<>();
        for (SystemFeatureApiEntity row : rows) {
            if (row.getResourceCode() != null && !row.getResourceCode().isBlank()) {
                resourceCodes.add(row.getResourceCode().trim());
                continue;
            }
            if (!seenHandlers.add(row.getHandlerKey())) {
                continue;
            }
            FeatureEndpointDescriptor descriptor = descriptorByKey.get(row.getHandlerKey());
            if (descriptor == null) {
                result.add(new FeatureBoundApiView(row.getHandlerKey(), null, null,
                    "接口已下线（绑定残留）", null, null, null));
                continue;
            }
            result.add(new FeatureBoundApiView(descriptor.handlerKey(), descriptor.httpMethod(),
                descriptor.path(), descriptor.summary(), descriptor.write(), descriptor.moduleLabel(), null));
        }
        for (String resourceCode : resourceCodes) {
            result.add(new FeatureBoundApiView("resource:" + resourceCode, null, null,
                "通用列表资源：/page 与 /list（按资源绑定）", Boolean.TRUE, "通用列表", resourceCode));
        }
        return result;
    }

    private SystemMenuEntity rootOf(SystemMenuEntity menu, Map<Long, SystemMenuEntity> menuById) {
        SystemMenuEntity current = menu;
        Set<Long> visited = new HashSet<>();
        while (current.getParentId() != null && menuById.containsKey(current.getParentId())
            && visited.add(current.getId())) {
            current = menuById.get(current.getParentId());
        }
        return current;
    }

    private int sortNoOf(SystemMenuEntity menu) {
        return menu == null || menu.getSortNo() == null ? 0 : menu.getSortNo();
    }

    private SystemMenuEntity pageOf(FeatureOverviewItemView item, Map<Long, SystemMenuEntity> menuById) {
        return item.pageMenuId() == null ? null : menuById.get(item.pageMenuId());
    }

    private SystemMenuEntity groupOf(FeatureOverviewItemView item, Map<Long, SystemMenuEntity> menuById) {
        SystemMenuEntity page = pageOf(item, menuById);
        return page == null ? null : rootOf(page, menuById);
    }

    private String nullSafe(String value) {
        return value == null ? "" : value;
    }

    @Override
    public List<PermissionOptionView> permissionOptions() {
        Map<String, List<PermissionEndpointInfoView>> registry = scanRegistry();

        // 启用且带权限码的菜单节点:权限码 → 中文名列表（按钮节点已退役，现在只剩页面节点）
        Map<String, List<String>> menuNamesByCode = systemMenuMapper.selectList(new LambdaQueryWrapper<SystemMenuEntity>()
                .eq(SystemMenuEntity::getStatus, CommonStatus.ACTIVE)
                .isNotNull(SystemMenuEntity::getPermissionCode)
                .ne(SystemMenuEntity::getPermissionCode, ""))
            .stream()
            .sorted(Comparator.comparing(SystemMenuEntity::getId))
            .collect(Collectors.groupingBy(SystemMenuEntity::getPermissionCode,
                Collectors.mapping(SystemMenuEntity::getMenuName, Collectors.toList())));
        // 按钮节点退役后，写操作码主要挂在页面功能上；用功能名兜底下拉文案，避免退化成裸权限码
        Map<String, String> featureNameByCode = systemFeatureMapper.selectList(
                new LambdaQueryWrapper<SystemFeatureEntity>())
            .stream()
            .filter(feature -> feature.getLegacyPermissionCode() != null
                && !feature.getLegacyPermissionCode().isBlank()
                && feature.getFeatureName() != null)
            .collect(Collectors.toMap(SystemFeatureEntity::getLegacyPermissionCode,
                SystemFeatureEntity::getFeatureName, (left, right) -> left));

        // 以注解扫描注册表为权威源:每个注册权限码生成一个选项,label 优先菜单名,其次功能名,最后码本身
        return registry.keySet().stream()
            .map(code -> {
                List<String> menuNames = menuNamesByCode.getOrDefault(code, List.of());
                String label = !menuNames.isEmpty()
                    ? menuNames.get(0)
                    : featureNameByCode.getOrDefault(code, code);
                return new PermissionOptionView(code, label, menuNames);
            })
            .sorted(Comparator.comparing(PermissionOptionView::code))
            .toList();
    }

    private List<RoleEntity> activeRoles() {
        return roleMapper.selectList(new LambdaQueryWrapper<RoleEntity>()
            .eq(RoleEntity::getStatus, CommonStatus.ACTIVE));
    }

    /**
     * 角色对权限码的持有关系 = 角色 permission_codes CSV ∪ 勾选携带该码的菜单节点 ∪ 携带该码的页面功能。
     * 三条来源分别标出:总览页要据此提示"撤销时该撤哪一路"。
     */
    private Map<String, List<PermissionRoleRefView>> buildRoleOwnership(List<RoleEntity> roles,
                                                                        List<SystemMenuEntity> permissionMenus) {
        Map<Long, String> codeByMenuId = permissionMenus.stream()
            .collect(Collectors.toMap(SystemMenuEntity::getId, SystemMenuEntity::getPermissionCode, (left, right) -> left));

        Map<Long, Set<String>> nodeCodesByRole = new HashMap<>();
        for (SystemRoleMenuEntity grant : systemRoleMenuMapper.selectList(null)) {
            String code = codeByMenuId.get(grant.getMenuId());
            if (code != null) {
                nodeCodesByRole.computeIfAbsent(grant.getRoleId(), key -> new HashSet<>()).add(code);
            }
        }

        // 2026-12 起权限码的主要来源是页面功能（功能携带 legacy_permission_code），
        // 角色持有的功能即持有该码；按钮节点退役后 fromMenuNode 只剩页面节点一条来源。
        Map<Long, String> legacyCodeByFeatureId = systemFeatureMapper.selectList(
                new LambdaQueryWrapper<SystemFeatureEntity>())
            .stream()
            .filter(feature -> feature.getLegacyPermissionCode() != null
                && !feature.getLegacyPermissionCode().isBlank())
            .collect(Collectors.toMap(SystemFeatureEntity::getId,
                SystemFeatureEntity::getLegacyPermissionCode, (left, right) -> left));
        Map<Long, Set<String>> featureCodesByRole = new HashMap<>();
        if (!legacyCodeByFeatureId.isEmpty()) {
            for (SystemRoleFeatureEntity grant : systemRoleFeatureMapper.selectList(null)) {
                String code = legacyCodeByFeatureId.get(grant.getFeatureId());
                if (code != null) {
                    featureCodesByRole.computeIfAbsent(grant.getRoleId(), key -> new HashSet<>()).add(code);
                }
            }
        }

        Map<String, List<PermissionRoleRefView>> result = new HashMap<>();
        for (RoleEntity role : roles) {
            Set<String> presetCodes = new HashSet<>(splitPermissionCodes(role.getPermissionCodes()));
            Set<String> menuCodes = nodeCodesByRole.getOrDefault(role.getId(), Set.of());
            Set<String> featureCodes = featureCodesByRole.getOrDefault(role.getId(), Set.of());
            Set<String> heldCodes = new TreeSet<>(presetCodes);
            heldCodes.addAll(menuCodes);
            heldCodes.addAll(featureCodes);
            for (String code : heldCodes) {
                result.computeIfAbsent(code, key -> new ArrayList<>())
                    .add(new PermissionRoleRefView(role.getId(), role.getRoleCode(), role.getRoleName(),
                        presetCodes.contains(code), menuCodes.contains(code), featureCodes.contains(code)));
            }
        }
        return result;
    }

    /**
     * 列表按钮对权限码的使用：新配置按 {@code featureKey} 关联到功能的 legacy 码，
     * 存量配置仍按 {@code permission} 直接认领。两者都归到同一个码上，撤销时才知道该动哪个按钮。
     */
    private Map<String, List<PermissionConfigButtonRefView>> buildConfigButtonUsage() {
        Map<String, String> codeByFeatureKey = systemFeatureMapper.selectList(
                new LambdaQueryWrapper<SystemFeatureEntity>())
            .stream()
            .filter(feature -> feature.getFeatureKey() != null && !feature.getFeatureKey().isBlank()
                && feature.getLegacyPermissionCode() != null
                && !feature.getLegacyPermissionCode().isBlank())
            .collect(Collectors.toMap(SystemFeatureEntity::getFeatureKey,
                SystemFeatureEntity::getLegacyPermissionCode, (left, right) -> left));
        Map<String, List<PermissionConfigButtonRefView>> result = new HashMap<>();
        for (ListConfigEntity config : listConfigMapper.selectList(null)) {
            String actionsJson = config.getActionsJson();
            if (actionsJson == null || actionsJson.isBlank()) {
                continue;
            }
            try {
                List<Map<String, Object>> actions = objectMapper.readValue(actionsJson, new TypeReference<>() {
                });
                for (Map<String, Object> action : actions) {
                    String code = action.get("permission") instanceof String permission ? permission : null;
                    if (code == null || code.isBlank()) {
                        if (action.get("featureKey") instanceof String featureKey) {
                            code = codeByFeatureKey.get(featureKey);
                        }
                    }
                    if (code == null || code.isBlank()) {
                        continue;
                    }
                    result.computeIfAbsent(code, key -> new ArrayList<>()).add(new PermissionConfigButtonRefView(
                        config.getResourceCode(),
                        config.getResourceName(),
                        text(action.get("action")),
                        text(action.get("label")),
                        text(action.get("position"))));
                }
            } catch (JsonProcessingException ignored) {
                // 单条配置 JSON 非法时跳过,不影响总览其余数据;配置保存入口已有校验
            }
        }
        return result;
    }

    /**
     * 扫描全部 Controller 的 @RequiresPermission 注解,构建 权限码 → 接口清单 注册表。
     * 方法级注解优先,其次类级;与 PermissionGuardAspect 的校验顺序保持一致。
     */
    private Map<String, List<PermissionEndpointInfoView>> scanRegistry() {
        Map<String, List<PermissionEndpointInfoView>> cached = registryCache;
        if (cached != null) {
            return cached;
        }
        synchronized (this) {
            if (registryCache == null) {
                Map<String, List<PermissionEndpointInfoView>> registry = new TreeMap<>();
                for (Map.Entry<RequestMappingInfo, HandlerMethod> entry : handlerMapping.getHandlerMethods().entrySet()) {
                    HandlerMethod handler = entry.getValue();
                    RequiresPermission annotation = handler.getMethodAnnotation(RequiresPermission.class);
                    if (annotation == null) {
                        annotation = handler.getBeanType().getAnnotation(RequiresPermission.class);
                    }
                    if (annotation == null) {
                        continue;
                    }
                    registry.computeIfAbsent(annotation.value(), key -> new ArrayList<>())
                        .add(toEndpointInfo(entry.getKey(), handler));
                }
                registryCache = registry;
            }
            return registryCache;
        }
    }

    private PermissionEndpointInfoView toEndpointInfo(RequestMappingInfo info, HandlerMethod handler) {
        RequestMethodsRequestCondition methodsCondition = info.getMethodsCondition();
        String method = methodsCondition.getMethods().isEmpty()
            ? "ANY"
            : methodsCondition.getMethods().stream().map(Enum::name).sorted().collect(Collectors.joining(","));
        PathPatternsRequestCondition pathPatterns = info.getPathPatternsCondition();
        String path = pathPatterns == null ? "" : String.join(",", pathPatterns.getPatternValues());
        Operation operation = handler.getMethodAnnotation(Operation.class);
        return new PermissionEndpointInfoView(method, path, operation == null ? null : operation.summary());
    }

    private PermissionMenuNodeRefView toMenuRef(SystemMenuEntity entity) {
        return new PermissionMenuNodeRefView(entity.getId(), entity.getMenuName(), entity.getMenuCode());
    }

    private List<String> splitPermissionCodes(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return java.util.Arrays.stream(raw.split(","))
            .map(String::trim)
            .filter(value -> !value.isEmpty())
            .toList();
    }

    private String text(Object value) {
        return value instanceof String string ? string : null;
    }
}
