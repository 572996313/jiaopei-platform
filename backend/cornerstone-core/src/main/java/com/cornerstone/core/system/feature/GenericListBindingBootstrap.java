package com.cornerstone.core.system.feature;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.common.status.CommonStatus;
import com.cornerstone.core.system.domain.SystemFeatureApiEntity;
import com.cornerstone.core.system.domain.SystemFeatureEntity;
import com.cornerstone.core.system.domain.SystemMenuEntity;
import com.cornerstone.core.system.domain.entity.ListConfigEntity;
import com.cornerstone.core.system.mapper.ListConfigMapper;
import com.cornerstone.core.system.mapper.SystemFeatureApiMapper;
import com.cornerstone.core.system.mapper.SystemFeatureMapper;
import com.cornerstone.core.system.mapper.SystemMenuMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

/**
 * 通用列表资源绑定引导（幂等）：把旧列表接口的功能绑定迁移到「资源 → 功能」。
 *
 * <p>优先复制旧接口（{@code query_meta_json.legacyEndpoint}）上已有的功能绑定；
 * 旧接口未绑定时，退化为绑定到列表配置 {@code menu_code} 对应页面下的全部功能，
 * 保证切换通用查询后原有授权角色不丢列表访问权。已存在的资源绑定不重复写入。</p>
 */
@Slf4j
@Component
@Order(110)
public class GenericListBindingBootstrap implements ApplicationRunner {

    private final ListConfigMapper listConfigMapper;
    private final SystemMenuMapper menuMapper;
    private final SystemFeatureMapper featureMapper;
    private final SystemFeatureApiMapper featureApiMapper;
    private final FeatureEndpointCatalog endpointCatalog;
    private final FeaturePermissionCache permissionCache;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;

    public GenericListBindingBootstrap(ListConfigMapper listConfigMapper,
                                       SystemMenuMapper menuMapper,
                                       SystemFeatureMapper featureMapper,
                                       SystemFeatureApiMapper featureApiMapper,
                                       FeatureEndpointCatalog endpointCatalog,
                                       FeaturePermissionCache permissionCache,
                                       TransactionTemplate transactionTemplate,
                                       ObjectMapper objectMapper) {
        this.listConfigMapper = listConfigMapper;
        this.menuMapper = menuMapper;
        this.featureMapper = featureMapper;
        this.featureApiMapper = featureApiMapper;
        this.endpointCatalog = endpointCatalog;
        this.permissionCache = permissionCache;
        this.transactionTemplate = transactionTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<ListConfigEntity> configs = listConfigMapper.selectList(
            new LambdaQueryWrapper<ListConfigEntity>()
                .eq(ListConfigEntity::getStatus, CommonStatus.ACTIVE));
        List<ListConfigEntity> genericConfigs = configs.stream()
            .filter(config -> StringUtils.hasText(config.getQueryTable()))
            .toList();
        if (genericConfigs.isEmpty()) {
            return;
        }
        Map<String, Long> menuIdByCode = new HashMap<>();
        for (SystemMenuEntity menu : menuMapper.selectList(
            new LambdaQueryWrapper<SystemMenuEntity>().eq(SystemMenuEntity::getPortal, "admin"))) {
            if (menu.getMenuCode() != null && "menu".equals(menu.getMenuType())) {
                menuIdByCode.putIfAbsent(menu.getMenuCode(), menu.getId());
            }
        }
        Map<Long, List<Long>> featureIdsByMenuId = new HashMap<>();
        for (SystemFeatureEntity feature : featureMapper.selectList(
            new LambdaQueryWrapper<SystemFeatureEntity>())) {
            if (feature.getPageMenuId() != null) {
                featureIdsByMenuId.computeIfAbsent(feature.getPageMenuId(), key -> new ArrayList<>())
                    .add(feature.getId());
            }
        }
        List<FeatureEndpointDescriptor> descriptors = endpointCatalog.list();
        Integer inserted = transactionTemplate.execute(status ->
            bindResources(genericConfigs, menuIdByCode, featureIdsByMenuId, descriptors));
        if (inserted != null && inserted > 0) {
            permissionCache.refresh();
            log.info("通用列表资源绑定引导完成：新增绑定 {} 条", inserted);
        }
    }

    private int bindResources(List<ListConfigEntity> configs,
                              Map<String, Long> menuIdByCode,
                              Map<Long, List<Long>> featureIdsByMenuId,
                              List<FeatureEndpointDescriptor> descriptors) {
        int inserted = 0;
        for (ListConfigEntity config : configs) {
            Set<Long> featureIds = new LinkedHashSet<>();
            Set<String> legacyKeys = legacyHandlerKeys(config, descriptors);
            if (!legacyKeys.isEmpty()) {
                List<SystemFeatureApiEntity> legacyBindings = featureApiMapper.selectList(
                    new LambdaQueryWrapper<SystemFeatureApiEntity>()
                        .in(SystemFeatureApiEntity::getHandlerKey, legacyKeys)
                        .eq(SystemFeatureApiEntity::getResourceCode, ""));
                for (SystemFeatureApiEntity binding : legacyBindings) {
                    if (binding.getFeatureId() != null) {
                        featureIds.add(binding.getFeatureId());
                    }
                }
            }
            if (featureIds.isEmpty() && StringUtils.hasText(config.getMenuCode())) {
                Long menuId = menuIdByCode.get(config.getMenuCode());
                if (menuId != null) {
                    featureIds.addAll(featureIdsByMenuId.getOrDefault(menuId, List.of()));
                }
            }
            if (featureIds.isEmpty()) {
                log.warn("通用列表资源 {} 未找到可迁移的功能绑定，请到「页面功能」中手工绑定",
                    config.getResourceCode());
                continue;
            }
            for (Long featureId : featureIds) {
                for (String handlerKey : GenericListHandlers.ALL) {
                    if (existsBinding(featureId, handlerKey, config.getResourceCode())) {
                        continue;
                    }
                    SystemFeatureApiEntity api = new SystemFeatureApiEntity();
                    api.setFeatureId(featureId);
                    api.setHandlerKey(handlerKey);
                    api.setResourceCode(config.getResourceCode());
                    api.setDeleted(Boolean.FALSE);
                    featureApiMapper.insert(api);
                    inserted++;
                }
            }
        }
        return inserted;
    }

    private boolean existsBinding(Long featureId, String handlerKey, String resourceCode) {
        Long count = featureApiMapper.selectCount(new LambdaQueryWrapper<SystemFeatureApiEntity>()
            .eq(SystemFeatureApiEntity::getFeatureId, featureId)
            .eq(SystemFeatureApiEntity::getHandlerKey, handlerKey)
            .eq(SystemFeatureApiEntity::getResourceCode, resourceCode));
        return count != null && count > 0;
    }

    private Set<String> legacyHandlerKeys(ListConfigEntity config,
                                          List<FeatureEndpointDescriptor> descriptors) {
        String legacy = legacyEndpoint(config.getQueryMetaJson());
        if (!StringUtils.hasText(legacy)) {
            return Set.of();
        }
        String expectedPath = legacy.startsWith("/api") ? legacy : "/api" + legacy;
        Set<String> keys = new LinkedHashSet<>();
        for (FeatureEndpointDescriptor descriptor : descriptors) {
            if (descriptor.write() || descriptor.path() == null) {
                continue;
            }
            for (String path : descriptor.path().split("、")) {
                if (expectedPath.equals(path.trim())) {
                    keys.add(descriptor.handlerKey());
                    break;
                }
            }
        }
        return keys;
    }

    private String legacyEndpoint(String queryMetaJson) {
        if (!StringUtils.hasText(queryMetaJson)) {
            return null;
        }
        try {
            JsonNode root = objectMapper.readTree(queryMetaJson);
            JsonNode legacy = root == null ? null : root.get("legacyEndpoint");
            return legacy != null && legacy.isTextual() ? legacy.asText().trim() : null;
        } catch (Exception exception) {
            log.warn("列表配置 query_meta_json 解析失败，跳过旧接口绑定迁移：{}", exception.getMessage());
            return null;
        }
    }
}
