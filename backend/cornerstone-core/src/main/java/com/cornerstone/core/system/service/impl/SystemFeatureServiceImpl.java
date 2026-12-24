package com.cornerstone.core.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.auth.domain.RoleEntity;
import com.cornerstone.core.auth.mapper.RoleMapper;
import com.cornerstone.core.auth.service.AuthApplicationService;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.status.CommonStatus;
import com.cornerstone.core.system.domain.SystemFeatureApiEntity;
import com.cornerstone.core.system.domain.SystemFeatureEntity;
import com.cornerstone.core.system.domain.SystemMenuEntity;
import com.cornerstone.core.system.domain.entity.ListConfigEntity;
import com.cornerstone.core.system.dto.FeatureApiView;
import com.cornerstone.core.system.dto.FeatureEndpointCatalogView;
import com.cornerstone.core.system.dto.FeatureEndpointView;
import com.cornerstone.core.system.dto.FeatureListResourceView;
import com.cornerstone.core.system.dto.FeaturePageView;
import com.cornerstone.core.system.dto.FeatureSaveRequest;
import com.cornerstone.core.system.dto.FeatureView;
import com.cornerstone.core.system.feature.FeatureEndpointCatalog;
import com.cornerstone.core.system.feature.FeatureEndpointDescriptor;
import com.cornerstone.core.system.feature.FeatureGrantService;
import com.cornerstone.core.system.feature.FeaturePermissionCache;
import com.cornerstone.core.system.feature.GenericListHandlers;
import com.cornerstone.core.system.mapper.ListConfigMapper;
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
import org.springframework.util.StringUtils;

@Service
public class SystemFeatureServiceImpl implements SystemFeatureService {

    private static final String PORTAL_ADMIN = "admin";
    private static final String TYPE_MENU = "menu";

    private final SystemFeatureMapper featureMapper;
    private final SystemFeatureApiMapper featureApiMapper;
    private final SystemRoleFeatureMapper roleFeatureMapper;
    private final SystemMenuMapper menuMapper;
    private final RoleMapper roleMapper;
    private final FeatureEndpointCatalog endpointCatalog;
    private final FeaturePermissionCache permissionCache;
    private final FeatureGrantService featureGrantService;
    private final ListConfigMapper listConfigMapper;
    private final ObjectProvider<AuthApplicationService> authApplicationService;

    public SystemFeatureServiceImpl(SystemFeatureMapper featureMapper,
                                    SystemFeatureApiMapper featureApiMapper,
                                    SystemRoleFeatureMapper roleFeatureMapper,
                                    SystemMenuMapper menuMapper,
                                    RoleMapper roleMapper,
                                    FeatureEndpointCatalog endpointCatalog,
                                    FeaturePermissionCache permissionCache,
                                    FeatureGrantService featureGrantService,
                                    ListConfigMapper listConfigMapper,
                                    ObjectProvider<AuthApplicationService> authApplicationService) {
        this.featureMapper = featureMapper;
        this.featureApiMapper = featureApiMapper;
        this.roleFeatureMapper = roleFeatureMapper;
        this.menuMapper = menuMapper;
        this.roleMapper = roleMapper;
        this.endpointCatalog = endpointCatalog;
        this.permissionCache = permissionCache;
        this.featureGrantService = featureGrantService;
        this.listConfigMapper = listConfigMapper;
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
            .filter(menu -> menu.getStatus() == null || CommonStatus.ACTIVE.equalsIgnoreCase(menu.getStatus()))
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
        Map<String, String> resourceNameByCode = resourceNameByCode();

        List<FeaturePageView> result = new ArrayList<>();
        for (SystemMenuEntity page : pages) {
            SystemMenuEntity group = groupByPageId.get(page.getId());
            List<FeatureView> views = featuresByPage.getOrDefault(page.getId(), List.of()).stream()
                .sorted(Comparator.comparingInt((SystemFeatureEntity feature) -> sortNoOf(feature))
                    .thenComparing(SystemFeatureEntity::getFeatureName))
                .map(feature -> toView(feature, page, descriptorByKey,
                    apisByFeature.getOrDefault(feature.getId(), List.of()), resourceNameByCode))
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
        return toView(feature, page, descriptorByKey(), apis, resourceNameByCode());
    }

    @Override
    public FeatureEndpointCatalogView endpointCatalog() {
        Map<String, List<String>> boundNamesByKey = new HashMap<>();
        Map<String, List<String>> boundNamesByResource = new HashMap<>();
        List<SystemFeatureEntity> activeFeatures = featureMapper.selectList(
                new LambdaQueryWrapper<SystemFeatureEntity>().eq(SystemFeatureEntity::getStatus, CommonStatus.ACTIVE));
        Map<Long, String> featureNameById = activeFeatures.stream()
            .collect(Collectors.toMap(SystemFeatureEntity::getId, SystemFeatureEntity::getFeatureName));
        if (!featureNameById.isEmpty()) {
            List<SystemFeatureApiEntity> apis = featureApiMapper.selectList(
                new LambdaQueryWrapper<SystemFeatureApiEntity>()
                    .in(SystemFeatureApiEntity::getFeatureId, featureNameById.keySet()));
            for (SystemFeatureApiEntity api : apis) {
                String featureName = featureNameById.get(api.getFeatureId());
                if (featureName == null) {
                    continue;
                }
                if (StringUtils.hasText(api.getResourceCode())) {
                    boundNamesByResource.computeIfAbsent(api.getResourceCode().trim(),
                            key -> new ArrayList<>())
                        .add(featureName);
                } else {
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
        return new FeatureEndpointCatalogView(endpoints, unboundWriteCount,
            listGenericResources(boundNamesByResource));
    }

    /** 可绑定到页面功能的通用列表资源：启用且配置了通用查询表的列表配置。 */
    private List<FeatureListResourceView> listGenericResources(
        Map<String, List<String>> boundNamesByResource) {
        List<ListConfigEntity> configs = listConfigMapper.selectList(
            new LambdaQueryWrapper<ListConfigEntity>()
                .eq(ListConfigEntity::getStatus, CommonStatus.ACTIVE));
        return configs.stream()
            .filter(config -> StringUtils.hasText(config.getQueryTable()))
            .sorted(Comparator.comparing(ListConfigEntity::getResourceCode,
                Comparator.nullsLast(String::compareTo)))
            .map(config -> {
                List<String> boundNames = boundNamesByResource
                    .getOrDefault(config.getResourceCode(), List.of()).stream()
                    .distinct().sorted().toList();
                return new FeatureListResourceView(
                    config.getResourceCode(),
                    config.getResourceName(),
                    config.getMenuCode(),
                    config.getEndpoint(),
                    config.getQueryTable(),
                    boundNames
                );
            })
            .toList();
    }

    @Override
    @Transactional
    public FeatureView create(FeatureSaveRequest request) {
        SystemMenuEntity page = requirePage(request.pageMenuId());
        List<String> handlerKeys = validateHandlerKeys(request.handlerKeys(), Set.of());
        List<String> resourceCodes = validateListResourceCodes(request.listResourceCodes(), Set.of());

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
        replaceApis(entity.getId(), handlerKeys, resourceCodes);
        permissionCache.refresh();
        return toView(entity, page, descriptorByKey(), apisOf(entity.getId()), resourceNameByCode());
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
        List<SystemFeatureApiEntity> currentApis = apisOf(featureId);
        Set<String> currentKeys = currentApis.stream()
            .filter(api -> !StringUtils.hasText(api.getResourceCode()))
            .map(SystemFeatureApiEntity::getHandlerKey)
            .collect(Collectors.toCollection(LinkedHashSet::new));
        Set<String> currentResourceCodes = currentApis.stream()
            .map(SystemFeatureApiEntity::getResourceCode)
            .filter(StringUtils::hasText)
            .map(String::trim)
            .collect(Collectors.toCollection(LinkedHashSet::new));
        List<String> handlerKeys = validateHandlerKeys(request.handlerKeys(), currentKeys);
        // 旧界面不传 listResourceCodes 时保持原绑定，避免编辑基础信息把资源绑定清空
        List<String> resourceCodes = request.listResourceCodes() == null
            ? currentResourceCodes.stream().sorted().toList()
            : validateListResourceCodes(request.listResourceCodes(), currentResourceCodes);
        String previousStatus = entity.getStatus();

        applyRequest(entity, request);
        if (entity.getSortNo() == null) {
            entity.setSortNo(nextSortNo(entity.getPageMenuId()));
        }
        featureMapper.updateById(entity);
        replaceApis(featureId, handlerKeys, resourceCodes);
        permissionCache.refresh();
        // 启停会改变登录快照里的功能与派生权限码，必须让持有该功能的在线会话重新登录；
        // 仅调整接口绑定由请求期缓存立即生效，不需要踢人。
        if (!java.util.Objects.equals(normalizeStatus(previousStatus), entity.getStatus())) {
            invalidateRolesHolding(featureId);
        }
        return toView(entity, page, descriptorByKey(), apisOf(featureId), resourceNameByCode());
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

    /** 功能状态：留空按启用兜底，兼容大写写法后统一走 {@link CommonStatus} 校验 */
    private String normalizeStatus(String status) {
        String value = status == null ? null : status.trim().toLowerCase();
        return CommonStatus.requireValidOrDefault("功能状态", value);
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

    /**
     * 校验通用列表资源编码：只接受启用且配置了通用查询表的列表配置；
     * 功能原有绑定即使配置已停用也允许保留，避免编辑功能时无法保存。
     */
    private List<String> validateListResourceCodes(List<String> requested, Set<String> existingCodes) {
        if (requested == null) {
            return List.of();
        }
        Set<String> available = new HashSet<>(existingCodes);
        List<ListConfigEntity> configs = listConfigMapper.selectList(
            new LambdaQueryWrapper<ListConfigEntity>()
                .eq(ListConfigEntity::getStatus, CommonStatus.ACTIVE));
        for (ListConfigEntity config : configs) {
            if (StringUtils.hasText(config.getQueryTable()) && config.getResourceCode() != null) {
                available.add(config.getResourceCode());
            }
        }
        Set<String> codes = new LinkedHashSet<>();
        for (String raw : requested) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            String code = raw.trim();
            if (!available.contains(code)) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "列表资源不存在或不支持通用查询：" + code + "；请刷新页面后重试");
            }
            codes.add(code);
        }
        return codes.stream().sorted().toList();
    }

    private void replaceApis(Long featureId, List<String> handlerKeys, List<String> resourceCodes) {
        featureApiMapper.physicalDeleteByFeatureId(featureId);
        Set<String> inserted = new LinkedHashSet<>();
        for (String handlerKey : handlerKeys) {
            insertApi(featureId, handlerKey, "", inserted);
        }
        for (String resourceCode : resourceCodes) {
            for (String handlerKey : GenericListHandlers.ALL) {
                insertApi(featureId, handlerKey, resourceCode, inserted);
            }
        }
    }

    private void insertApi(Long featureId, String handlerKey, String resourceCode,
                           Set<String> inserted) {
        if (!inserted.add(handlerKey + "\u0000" + resourceCode)) {
            return;
        }
        SystemFeatureApiEntity api = new SystemFeatureApiEntity();
        api.setFeatureId(featureId);
        api.setHandlerKey(handlerKey);
        api.setResourceCode(resourceCode);
        api.setDeleted(Boolean.FALSE);
        featureApiMapper.insert(api);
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
        if (page.getStatus() != null && !CommonStatus.ACTIVE.equalsIgnoreCase(page.getStatus())) {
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
                               List<SystemFeatureApiEntity> apis,
                               Map<String, String> resourceNameByCode) {
        List<FeatureApiView> apiViews = new ArrayList<>(apis.stream()
            .filter(api -> !StringUtils.hasText(api.getResourceCode()))
            .map(api -> toApiView(api.getHandlerKey(), descriptorByKey))
            .toList());
        // 通用列表资源一对 handlerKey 同时绑定 /page 与 /list，展示时合并为一条资源记录
        apis.stream()
            .map(SystemFeatureApiEntity::getResourceCode)
            .filter(StringUtils::hasText)
            .map(String::trim)
            .distinct()
            .sorted()
            .forEach(resourceCode -> {
                String resourceName = resourceNameByCode.getOrDefault(resourceCode, resourceCode);
                apiViews.add(new FeatureApiView(
                    GenericListHandlers.LIST_HANDLER_KEY,
                    "GET",
                    "/api/system/lists/" + resourceCode + "/list",
                    resourceName + "（通用列表查询）",
                    "通用列表查询",
                    true,
                    resourceCode,
                    resourceName
                ));
            });
        apiViews.sort(Comparator.comparing(FeatureApiView::exists).reversed()
            .thenComparing(FeatureApiView::httpMethod, Comparator.nullsLast(String::compareTo))
            .thenComparing(FeatureApiView::path, Comparator.nullsLast(String::compareTo)));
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

    private Map<String, String> resourceNameByCode() {
        Map<String, String> result = new LinkedHashMap<>();
        for (ListConfigEntity config : listConfigMapper.selectList(
            new LambdaQueryWrapper<ListConfigEntity>()
                .select(ListConfigEntity::getResourceCode, ListConfigEntity::getResourceName))) {
            if (config.getResourceCode() != null) {
                result.putIfAbsent(config.getResourceCode(), config.getResourceName());
            }
        }
        return result;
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