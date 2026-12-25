package com.cornerstone.core.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.auth.domain.RoleEntity;
import com.cornerstone.core.auth.mapper.RoleMapper;
import com.cornerstone.core.common.status.CommonStatus;
import com.cornerstone.core.system.domain.SystemFeatureApiEntity;
import com.cornerstone.core.system.domain.SystemFeatureEntity;
import com.cornerstone.core.system.domain.SystemMenuEntity;
import com.cornerstone.core.system.domain.SystemRoleFeatureEntity;
import com.cornerstone.core.system.dto.FeatureOverviewViews.FeatureBoundApiView;
import com.cornerstone.core.system.dto.FeatureOverviewViews.FeatureOverviewItemView;
import com.cornerstone.core.system.dto.FeatureOverviewViews.FeatureOverviewView;
import com.cornerstone.core.system.dto.FeatureOverviewViews.FeatureRoleRefView;
import com.cornerstone.core.system.dto.FeatureOverviewViews.UnboundWriteApiView;
import com.cornerstone.core.system.feature.FeatureEndpointCatalog;
import com.cornerstone.core.system.feature.FeatureEndpointDescriptor;
import com.cornerstone.core.system.mapper.SystemFeatureApiMapper;
import com.cornerstone.core.system.mapper.SystemFeatureMapper;
import com.cornerstone.core.system.mapper.SystemMenuMapper;
import com.cornerstone.core.system.mapper.SystemRoleFeatureMapper;
import com.cornerstone.core.system.service.PermissionOverviewService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/**
 * 功能视角权限总览：页面 → 功能 → 绑定接口/持有角色。
 * 权限码视角（注解扫描注册表）已随权限码一并退役。
 */
@Service
public class PermissionOverviewServiceImpl implements PermissionOverviewService {

    private final RoleMapper roleMapper;
    private final SystemMenuMapper systemMenuMapper;
    private final SystemRoleFeatureMapper systemRoleFeatureMapper;
    private final SystemFeatureMapper systemFeatureMapper;
    private final SystemFeatureApiMapper featureApiMapper;
    private final FeatureEndpointCatalog endpointCatalog;

    public PermissionOverviewServiceImpl(RoleMapper roleMapper,
                                         SystemMenuMapper systemMenuMapper,
                                         SystemRoleFeatureMapper systemRoleFeatureMapper,
                                         SystemFeatureMapper systemFeatureMapper,
                                         SystemFeatureApiMapper featureApiMapper,
                                         FeatureEndpointCatalog endpointCatalog) {
        this.roleMapper = roleMapper;
        this.systemMenuMapper = systemMenuMapper;
        this.systemRoleFeatureMapper = systemRoleFeatureMapper;
        this.systemFeatureMapper = systemFeatureMapper;
        this.featureApiMapper = featureApiMapper;
        this.endpointCatalog = endpointCatalog;
    }

    /**
     * 功能视角总览：页面 → 功能 → 接口/角色。功能携带的旧权限码只作过渡信息展示，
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
                descriptor.summary(), descriptor.moduleLabel(),
                descriptor.featureKeys().isEmpty() ? null : String.join(",", descriptor.featureKeys())))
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

    private List<RoleEntity> activeRoles() {
        return roleMapper.selectList(new LambdaQueryWrapper<RoleEntity>()
            .eq(RoleEntity::getStatus, CommonStatus.ACTIVE));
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
}
