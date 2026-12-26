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
import java.util.ArrayList;
import java.util.HashMap;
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
 * 通用列表资源绑定引导（幂等）：按列表配置 {@code menu_code} 对应页面下的全部功能，
 * 为尚无任何绑定的通用列表资源补齐 {@code sys_feature_api} 资源绑定。
 *
 * <p>只在资源尚无绑定时初始化；资源已有绑定后不再自动补绑，管理员在「页面功能」里
 * 调整或解绑的结果不会被重启复活，新增功能需要访问列表资源时由管理员手工勾选。</p>
 */
@Slf4j
@Component
@Order(110)
public class GenericListBindingBootstrap implements ApplicationRunner {

    private final ListConfigMapper listConfigMapper;
    private final SystemMenuMapper menuMapper;
    private final SystemFeatureMapper featureMapper;
    private final SystemFeatureApiMapper featureApiMapper;
    private final FeaturePermissionCache permissionCache;
    private final TransactionTemplate transactionTemplate;

    public GenericListBindingBootstrap(ListConfigMapper listConfigMapper,
                                       SystemMenuMapper menuMapper,
                                       SystemFeatureMapper featureMapper,
                                       SystemFeatureApiMapper featureApiMapper,
                                       FeaturePermissionCache permissionCache,
                                       TransactionTemplate transactionTemplate) {
        this.listConfigMapper = listConfigMapper;
        this.menuMapper = menuMapper;
        this.featureMapper = featureMapper;
        this.featureApiMapper = featureApiMapper;
        this.permissionCache = permissionCache;
        this.transactionTemplate = transactionTemplate;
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
        Integer inserted = transactionTemplate.execute(status ->
            bindResources(genericConfigs, menuIdByCode, featureIdsByMenuId));
        if (inserted != null && inserted > 0) {
            permissionCache.refresh();
            log.info("通用列表资源绑定引导完成：新增绑定 {} 条", inserted);
        }
    }

    private int bindResources(List<ListConfigEntity> configs,
                              Map<String, Long> menuIdByCode,
                              Map<Long, List<Long>> featureIdsByMenuId) {
        int inserted = 0;
        for (ListConfigEntity config : configs) {
            if (!StringUtils.hasText(config.getResourceCode())
                || hasResourceBinding(config.getResourceCode())) {
                continue;
            }
            Set<Long> featureIds = new LinkedHashSet<>();
            if (StringUtils.hasText(config.getMenuCode())) {
                Long menuId = menuIdByCode.get(config.getMenuCode());
                if (menuId != null) {
                    featureIds.addAll(featureIdsByMenuId.getOrDefault(menuId, List.of()));
                }
            }
            if (featureIds.isEmpty()) {
                log.warn("通用列表资源 {} 未找到可绑定的页面功能，请到「页面功能」中手工绑定",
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

    private boolean hasResourceBinding(String resourceCode) {
        Long count = featureApiMapper.selectCount(new LambdaQueryWrapper<SystemFeatureApiEntity>()
            .eq(SystemFeatureApiEntity::getResourceCode, resourceCode));
        return count != null && count > 0;
    }

    private boolean existsBinding(Long featureId, String handlerKey, String resourceCode) {
        Long count = featureApiMapper.selectCount(new LambdaQueryWrapper<SystemFeatureApiEntity>()
            .eq(SystemFeatureApiEntity::getFeatureId, featureId)
            .eq(SystemFeatureApiEntity::getHandlerKey, handlerKey)
            .eq(SystemFeatureApiEntity::getResourceCode, resourceCode));
        return count != null && count > 0;
    }
}
