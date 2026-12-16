package com.cornerstone.core.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.auth.domain.RoleEntity;
import com.cornerstone.core.auth.mapper.RoleMapper;
import com.cornerstone.core.auth.service.AuthApplicationService;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.system.domain.SystemFeatureApiEntity;
import com.cornerstone.core.system.domain.SystemFeatureEntity;
import com.cornerstone.core.system.domain.SystemMenuEntity;
import com.cornerstone.core.system.dto.FeatureApiView;
import com.cornerstone.core.system.dto.FeatureEndpointCatalogView;
import com.cornerstone.core.system.dto.FeatureEndpointView;
import com.cornerstone.core.system.dto.FeaturePageView;
import com.cornerstone.core.system.dto.FeatureSaveRequest;
import com.cornerstone.core.system.dto.FeatureView;
import com.cornerstone.core.system.feature.FeatureEndpointCatalog;
import com.cornerstone.core.system.feature.FeatureEndpointDescriptor;
import com.cornerstone.core.system.feature.FeatureGrantService;
import com.cornerstone.core.system.feature.FeaturePermissionCache;
import com.cornerstone.core.system.mapper.SystemFeatureApiMapper;
import com.cornerstone.core.system.mapper.SystemFeatureMapper;
import com.cornerstone.core.system.mapper.SystemMenuMapper;
import com.cornerstone.core.system.mapper.SystemRoleFeatureMapper;
import com.cornerstone.core.system.service.SystemFeatureService;
import java.util.ArrayList;
import java.util.Comparator;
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
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SystemFeatureServiceImpl implements SystemFeatureService {

    private static final String PORTAL_ADMIN = "admin";
    private static final String TYPE_MENU = "menu";
    private static final String ACTIVE = "active";
    private static final String DISABLED = "disabled";

    private final SystemFeatureMapper featureMapper;
    private final SystemFeatureApiMapper featureApiMapper;
    private final SystemRoleFeatureMapper roleFeatureMapper;
    private final SystemMenuMapper menuMapper;
    private final RoleMapper roleMapper;
    private final FeatureEndpointCatalog endpointCatalog;
    private final FeaturePermissionCache permissionCache;
    private final FeatureGrantService featureGrantService;
    private final ObjectProvider<AuthApplicationService> authApplicationService;

    public SystemFeatureServiceImpl(SystemFeatureMapper featureMapper,
                                    SystemFeatureApiMapper featureApiMapper,
                                    SystemRoleFeatureMapper roleFeatureMapper,
                                    SystemMenuMapper menuMapper,
                                    RoleMapper roleMapper,
                                    FeatureEndpointCatalog endpointCatalog,
                                    FeaturePermissionCache permissionCache,
                                    FeatureGrantService featureGrantService,
                                    ObjectProvider<AuthApplicationService> authApplicationService) {
        this.featureMapper = featureMapper;
        this.featureApiMapper = featureApiMapper;
        this.roleFeatureMapper = roleFeatureMapper;
        this.menuMapper = menuMapper;
        this.roleMapper = roleMapper;
        this.endpointCatalog = endpointCatalog;
        this.permissionCache = permissionCache;
        this.featureGrantService = featureGrantService;
        this.authApplicationService = authApplicationService;
    }

    @Override
    public List<FeaturePageView> pages() {
        List<SystemMenuEntity> menus = menuMapper.selectList(new LambdaQueryWrapper<SystemMenuEntity>()
            .eq(SystemMenuEntity::getPortal, PORTAL_ADMIN));
        Map<Long, SystemMenuEntity> menuById = menus.stream()
            .collect(Collectors.toMap(SystemMenuEntity::getId, Function.identity(),
                (left, right) -> left, HashMap::new));
        Map<Long, SystemMenuEntity> groupByPageId = new HashMap<>();
        for (SystemMenuEntity menu : menus) {
            if (TYPE_MENU.equals(menu.getMenuType())) {
                groupByPageId.put(menu.getId(), topLevelMenu(menu, menuById));
            }
        }

        List<SystemMenuEntity> pages = menus.stream()
            .filter(menu -> TYPE_MENU.equals(menu.getMenuType()))
            .filter(menu -> menu.getStatus() == null || ACTIVE.equalsIgnoreCase(menu.getStatus()))
            .sorted(Comparator
                .comparingInt((SystemMenuEntity menu) -> sortNoOf(groupByPageId.get(menu.getId())))
                .thenComparing(menu -> menuCodeOf(groupByPageId.get(menu.getId())))
                .thenComparingInt((SystemMenuEntity menu) -> sortNoOf(menu))
                .thenComparing(SystemMenuEntity::getMenuCode))
            .toList();
        if (pages.isEmpty()) {
            return List.of();
        }

        List<SystemFeatureEntity> features = featureMapper.selectList(new LambdaQueryWrapper<SystemFeatureEntity>());
        Map<Long, List<SystemFeatureEntity>> featuresByPage = features.stream()
            .collect(Collectors.groupingBy(SystemFeatureEntity::getPageMenuId));
        Map<String, FeatureEndpointDescriptor> descriptorByKey = descriptorByKey();
        Map<Long, List<SystemFeatureApiEntity>> apisByFeature = apisByFeature();

        List<FeaturePageView> result = new ArrayList<>();
        for (SystemMenuEntity page : pages) {
            SystemMenuEntity group = groupByPageId.get(page.getId());
            List<FeatureView> views = featuresByPage.getOrDefault(page.getId(), List.of()).stream()
                .sorted(Comparator.comparingInt((SystemFeatureEntity feature) -> sortNoOf(feature))
                    .thenComparing(SystemFeatureEntity::getFeatureName))
                .map(feature -> toView(feature, page, descriptorByKey,
                    apisByFeature.getOrDefault(feature.getId(), List.of())))
                .toList();
            result.add(new FeaturePageView(
                page.getId(),
                page.getMenuCode(),
                page.getMenuName(),
                page.getPath(),
                group == null ? page.getId() : group.getId(),
                group == null ? page.getMenuName() : group.getMenuName(),
                views
            ));
        }
        return result;
    }

    @Override
    public FeatureView detail(Long featureId) {
        SystemFeatureEntity feature = requireFeature(featureId);
        SystemMenuEntity page = menuMapper.selectById(feature.getPageMenuId());
        List<SystemFeatureApiEntity> apis = featureApiMapper.selectList(
            new LambdaQueryWrapper<SystemFeatureApiEntity>()
                .eq(SystemFeatureApiEntity::getFeatureId, featureId));
        return toView(feature, page, descriptorByKey(), apis);
    }

    @Override
    public FeatureEndpointCatalogView endpointCatalog() {
        Map<String, List<String>> boundNamesByKey = new HashMap<>();
        List<SystemFeatureEntity> activeFeatures = featureMapper.selectList(
                new LambdaQueryWrapper<SystemFeatureEntity>().eq(SystemFeatureEntity::getStatus, ACTIVE));
        Map<Long, String> featureNameById = activeFeatures.stream()
            .collect(Collectors.toMap(SystemFeatureEntity::getId, SystemFeatureEntity::getFeatureName));
        if (!featureNameById.isEmpty()) {
            List<SystemFeatureApiEntity> apis = featureApiMapper.selectList(
                new LambdaQueryWrapper<SystemFeatureApiEntity>()
                    .in(SystemFeatureApiEntity::getFeatureId, featureNameById.keySet()));
            for (SystemFeatureApiEntity api : apis) {
                String featureName = featureNameById.get(api.getFeatureId());
                if (featureName != null) {
                    boundNamesByKey.computeIfAbsent(api.getHandlerKey(), key -> new ArrayList<>())
                        .add(featureName);
                }
            }
        }

        List<FeatureEndpointDescriptor> descriptors = endpointCatalog.list();
        int unboundWriteCount = 0;
        List<FeatureEndpointView> endpoints = new ArrayList<>();
        for (FeatureEndpointDescriptor descriptor : descriptors) {
            List<String> boundNames = boundNamesByKey.getOrDefault(descriptor.handlerKey(), List.of())
                .stream()
                .distinct()
                .sorted()
                .toList();
            if (descriptor.write() && boundNames.isEmpty()) {
                unboundWriteCount++;
            }
            endpoints.add(new FeatureEndpointView(
                descriptor.handlerKey(),
                descriptor.httpMethod(),
                descriptor.path(),
                descriptor.summary(),
                descriptor.controllerName(),
                descriptor.moduleLabel(),
                descriptor.write(),
                boundNames
            ));
        }
        return new FeatureEndpointCatalogView(endpoints, unboundWriteCount);
    }

    @Override
    @Transactional
    public FeatureView create(FeatureSaveRequest request) {
        SystemMenuEntity page = requirePage(request.pageMenuId());
        List<String> handlerKeys = validateHandlerKeys(request.handlerKeys(), Set.of());

        SystemFeatureEntity entity = new SystemFeatureEntity();
        entity.setPageMenuId(page.getId());
        entity.setFeatureKey(generateFeatureKey(page.getMenuCode()));
        applyRequest(entity, request);
        entity.setBuiltIn(Boolean.FALSE);
        if (entity.getSortNo() == null) {
            entity.setSortNo(nextSortNo(page.getId()));
        }
        entity.setDeleted(Boolean.FALSE);
        featureMapper.insert(entity);
        replaceApis(entity.getId(), handlerKeys);
        permissionCache.refresh();
        return toView(entity, page, descriptorByKey(), apisOf(entity.getId()));
    }

    @Override
    @Transactional
    public FeatureView update(Long featureId, FeatureSaveRequest request) {
        SystemFeatureEntity entity = requireFeature(featureId);
        if (!entity.getPageMenuId().equals(request.pageMenuId())) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "功能不能跨页面移动；请在目标页面新建功能后再删除旧功能");
        }
        SystemMenuEntity page = requirePage(entity.getPageMenuId());
        Set<String> currentKeys = apisOf(featureId).stream()
            .map(SystemFeatureApiEntity::getHandlerKey)
            .collect(Collectors.toCollection(LinkedHashSet::new));
        List<String> handlerKeys = validateHandlerKeys(request.handlerKeys(), currentKeys);
        String previousStatus = entity.getStatus();

        applyRequest(entity, request);
        if (entity.getSortNo() == null) {
            entity.setSortNo(nextSortNo(entity.getPageMenuId()));
        }
        featureMapper.updateById(entity);
        replaceApis(featureId, handlerKeys);
        permissionCache.refresh();
        // 启停会改变登录快照里的功能与派生权限码，必须让持有该功能的在线会话重新登录；
        // 仅调整接口绑定由请求期缓存立即生效，不需要踢人。
        if (!java.util.Objects.equals(normalizeStatus(previousStatus), entity.getStatus())) {
            invalidateRolesHolding(featureId);
        }
        return toView(entity, page, descriptorByKey(), apisOf(featureId));
    }

    @Override
    @Transactional
    public void delete(Long featureId) {
        SystemFeatureEntity entity = requireFeature(featureId);
        if (Boolean.TRUE.equals(entity.getBuiltIn())) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "内置功能不允许删除；如不再使用请停用");
        }
        String legacyCode = entity.getLegacyPermissionCode();
        Set<Long> affectedRoleIds = new LinkedHashSet<>(
            featureGrantService.roleIdsHoldingFeature(featureId));
        roleFeatureMapper.physicalDeleteByFeatureId(featureId);
        featureApiMapper.physicalDeleteByFeatureId(featureId);
        featureMapper.physicalDeleteById(featureId);
        // 过渡期收口：功能删除后旧码若已没有任何功能认领，必须同时从角色 CSV 里抹掉，
        // 否则 orphan 码会重新生效（登录快照会把它当未迁移码放行），等于删功能反而恢复旧权限。
        if (legacyCode != null && !legacyCode.isBlank() && !legacyCodeStillOwned(legacyCode)) {
            affectedRoleIds.addAll(stripLegacyCodeFromRoles(legacyCode));
        }
        permissionCache.refresh();
        for (Long roleId : affectedRoleIds) {
            authApplicationService.getObject().invalidateUserSessionsByRole(roleId);
        }
    }

    private boolean legacyCodeStillOwned(String legacyCode) {
        Long count = featureMapper.selectCount(new LambdaQueryWrapper<SystemFeatureEntity>()
            .eq(SystemFeatureEntity::getLegacyPermissionCode, legacyCode));
        return count != null && count > 0;
    }

    /** 从角色 CSV 移除指定旧码，返回实际改动的角色；只用于该码已无功能认领的退役场景。 */
    private List<Long> stripLegacyCodeFromRoles(String legacyCode) {
        List<Long> changedRoleIds = new ArrayList<>();
        for (RoleEntity role : roleMapper.selectList(new LambdaQueryWrapper<RoleEntity>())) {
            List<String> codes = splitCodes(role.getPermissionCodes());
            if (!codes.remove(legacyCode)) {
                continue;
            }
            role.setPermissionCodes(String.join(",", codes));
            roleMapper.updateById(role);
            changedRoleIds.add(role.getId());
        }
        return changedRoleIds;
    }

    private List<String> splitCodes(String raw) {
        if (raw == null || raw.isBlank()) {
            return new ArrayList<>();
        }
        return java.util.Arrays.stream(raw.split(","))
            .map(String::trim)
            .filter(value -> !value.isBlank())
            .collect(Collectors.toCollection(ArrayList::new));
    }

    private void applyRequest(SystemFeatureEntity entity, FeatureSaveRequest request) {
        entity.setFeatureName(trimToNull(request.featureName()));
        entity.setDescription(trimToNull(request.description()));
        entity.setSensitiveFlag(Boolean.TRUE.equals(request.sensitive()));
        entity.setSortNo(request.sortNo());
        entity.setStatus(normalizeStatus(request.status()));
        entity.setRemark(trimToNull(request.remark()));
    }

    private String normalizeStatus(String status) {
        if (status == null || status.isBlank()) {
            return ACTIVE;
        }
        String value = status.trim().toLowerCase();
        if (!ACTIVE.equals(value) && !DISABLED.equals(value)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "功能状态只能是 active 或 disabled");
        }
        return value;
    }

    private List<String> validateHandlerKeys(List<String> requested, Set<String> existingKeys) {
        if (requested == null) {
            return List.of();
        }
        Set<String> available = new HashSet<>(endpointCatalog.handlerKeys());
        available.addAll(existingKeys);
        Set<String> keys = new LinkedHashSet<>();
        for (String raw : requested) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            String key = raw.trim();
            if (!available.contains(key)) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "接口已不存在或不属于当前业务接口：" + key + "；请刷新接口目录后重试");
            }
            keys.add(key);
        }
        return keys.stream().sorted().toList();
    }

    private void replaceApis(Long featureId, List<String> handlerKeys) {
        featureApiMapper.physicalDeleteByFeatureId(featureId);
        for (String handlerKey : handlerKeys) {
            SystemFeatureApiEntity api = new SystemFeatureApiEntity();
            api.setFeatureId(featureId);
            api.setHandlerKey(handlerKey);
            api.setDeleted(Boolean.FALSE);
            featureApiMapper.insert(api);
        }
    }

    private void invalidateRolesHolding(Long featureId) {
        for (Long roleId : featureGrantService.roleIdsHoldingFeature(featureId)) {
            authApplicationService.getObject().invalidateUserSessionsByRole(roleId);
        }
    }

    private SystemFeatureEntity requireFeature(Long featureId) {
        SystemFeatureEntity feature = featureId == null ? null : featureMapper.selectById(featureId);
        if (feature == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "页面功能不存在：" + featureId);
        }
        return feature;
    }

    private SystemMenuEntity requirePage(Long pageMenuId) {
        SystemMenuEntity page = pageMenuId == null ? null : menuMapper.selectById(pageMenuId);
        if (page == null || !PORTAL_ADMIN.equals(page.getPortal())
            || !TYPE_MENU.equals(page.getMenuType())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "所属页面不存在或不是管理端页面节点");
        }
        if (page.getStatus() != null && !ACTIVE.equalsIgnoreCase(page.getStatus())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "所属页面已停用，不能维护功能");
        }
        return page;
    }

    private String generateFeatureKey(String pageMenuCode) {
        String prefix = pageMenuCode == null || pageMenuCode.isBlank() ? "feature" : pageMenuCode;
        for (int attempt = 0; attempt < 5; attempt++) {
            String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
            String key = prefix + "-" + suffix;
            Long count = featureMapper.selectCount(new LambdaQueryWrapper<SystemFeatureEntity>()
                .eq(SystemFeatureEntity::getFeatureKey, key));
            if (count == null || count == 0) {
                return key;
            }
        }
        throw new BusinessException(ResultCode.BAD_REQUEST, "功能键生成失败，请重试");
    }

    private int nextSortNo(Long pageMenuId) {
        return featureMapper.selectList(new LambdaQueryWrapper<SystemFeatureEntity>()
                .eq(SystemFeatureEntity::getPageMenuId, pageMenuId))
            .stream()
            .mapToInt((SystemFeatureEntity feature) -> sortNoOf(feature))
            .max()
            .orElse(0) + 10;
    }

    private FeatureView toView(SystemFeatureEntity feature, SystemMenuEntity page,
                               Map<String, FeatureEndpointDescriptor> descriptorByKey,
                               List<SystemFeatureApiEntity> apis) {
        List<FeatureApiView> apiViews = apis.stream()
            .map(api -> toApiView(api.getHandlerKey(), descriptorByKey))
            .sorted(Comparator.comparing(FeatureApiView::exists).reversed()
                .thenComparing(FeatureApiView::httpMethod, Comparator.nullsLast(String::compareTo))
                .thenComparing(FeatureApiView::path, Comparator.nullsLast(String::compareTo)))
            .toList();
        return new FeatureView(
            feature.getId(),
            feature.getPageMenuId(),
            page == null ? null : page.getMenuCode(),
            page == null ? null : page.getMenuName(),
            feature.getFeatureKey(),
            feature.getFeatureName(),
            feature.getDescription(),
            feature.getSensitiveFlag(),
            feature.getBuiltIn(),
            feature.getSortNo(),
            feature.getStatus(),
            feature.getRemark(),
            apiViews,
            feature.getUpdatedAt()
        );
    }

    private FeatureApiView toApiView(String handlerKey,
                                     Map<String, FeatureEndpointDescriptor> descriptorByKey) {
        FeatureEndpointDescriptor descriptor = descriptorByKey.get(handlerKey);
        if (descriptor == null) {
            return new FeatureApiView(handlerKey, "-", null, "接口已不存在，请重新选择", null, false);
        }
        return new FeatureApiView(
            handlerKey,
            descriptor.httpMethod(),
            descriptor.path(),
            descriptor.summary(),
            descriptor.controllerName(),
            true
        );
    }

    private Map<String, FeatureEndpointDescriptor> descriptorByKey() {
        return endpointCatalog.list().stream()
            .collect(Collectors.toMap(FeatureEndpointDescriptor::handlerKey, Function.identity(),
                (left, right) -> left, LinkedHashMap::new));
    }

    private Map<Long, List<SystemFeatureApiEntity>> apisByFeature() {
        return featureApiMapper.selectList(new LambdaQueryWrapper<>()).stream()
            .collect(Collectors.groupingBy(SystemFeatureApiEntity::getFeatureId));
    }

    private List<SystemFeatureApiEntity> apisOf(Long featureId) {
        return featureApiMapper.selectList(new LambdaQueryWrapper<SystemFeatureApiEntity>()
            .eq(SystemFeatureApiEntity::getFeatureId, featureId));
    }

    private SystemMenuEntity topLevelMenu(SystemMenuEntity menu, Map<Long, SystemMenuEntity> menuById) {
        SystemMenuEntity current = menu;
        Set<Long> visited = new HashSet<>();
        while (current.getParentId() != null && visited.add(current.getId())) {
            SystemMenuEntity parent = menuById.get(current.getParentId());
            if (parent == null) {
                break;
            }
            current = parent;
        }
        return current;
    }

    private static int sortNoOf(SystemFeatureEntity feature) {
        return feature.getSortNo() == null ? 0 : feature.getSortNo();
    }

    private static int sortNoOf(SystemMenuEntity menu) {
        return menu == null || menu.getSortNo() == null ? 0 : menu.getSortNo();
    }

    private static String menuCodeOf(SystemMenuEntity menu) {
        return menu == null || menu.getMenuCode() == null ? "" : menu.getMenuCode();
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}