package com.cornerstone.core.system.feature;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.common.status.CommonStatus;
import com.cornerstone.core.system.domain.SystemFeatureEntity;
import com.cornerstone.core.system.domain.SystemMenuEntity;
import com.cornerstone.core.system.domain.entity.FormConfigEntity;
import com.cornerstone.core.system.domain.entity.ListConfigEntity;
import com.cornerstone.core.system.mapper.FormConfigMapper;
import com.cornerstone.core.system.mapper.ListConfigMapper;
import com.cornerstone.core.system.mapper.SystemFeatureMapper;
import com.cornerstone.core.system.mapper.SystemMenuMapper;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 一次性回填：把表单提交按钮的旧权限码换成页面功能键。
 *
 * <p>{@code sys_form_config.submit_feature_keys} 是提交按钮的新判权口径（逗号分隔、任一命中即可见）。
 * 存量配置只有 {@code submit_permission}，这里按「表单所属资源 → 列表配置 → 页面 → 同页同旧码的启用功能」
 * 换算成功能键集合；同页同码有多个功能时全部写入，语义是「拥有其中任一功能就能提交」。
 * 对不上页面或功能时保留旧码不动，等人工在「表单配置」里选择。</p>
 *
 * <p>幂等：只处理 {@code submit_feature_keys} 为空的表单；排在
 * {@link CapabilityFeatureBootstrap}（{@code @Order(110)}）之后，保证能力功能已换键。</p>
 */
@Slf4j
@Component
@Order(130)
public class FormSubmitFeatureBackfill implements ApplicationRunner {

    private final FormConfigMapper formConfigMapper;
    private final ListConfigMapper listConfigMapper;
    private final SystemMenuMapper menuMapper;
    private final SystemFeatureMapper featureMapper;
    private final TransactionTemplate transactionTemplate;

    public FormSubmitFeatureBackfill(FormConfigMapper formConfigMapper,
                                     ListConfigMapper listConfigMapper,
                                     SystemMenuMapper menuMapper,
                                     SystemFeatureMapper featureMapper,
                                     TransactionTemplate transactionTemplate) {
        this.formConfigMapper = formConfigMapper;
        this.listConfigMapper = listConfigMapper;
        this.menuMapper = menuMapper;
        this.featureMapper = featureMapper;
        this.transactionTemplate = transactionTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<FormConfigEntity> configs = formConfigMapper.selectList(
            new LambdaQueryWrapper<FormConfigEntity>()
                .isNotNull(FormConfigEntity::getSubmitPermission)
                .ne(FormConfigEntity::getSubmitPermission, ""));
        configs.removeIf(config -> config.getSubmitFeatureKeys() != null
            && !config.getSubmitFeatureKeys().isBlank());
        if (configs.isEmpty()) {
            return;
        }
        Map<String, String> menuCodeByResource = listConfigMapper.selectList(null).stream()
            .filter(config -> config.getMenuCode() != null && !config.getMenuCode().isBlank())
            .collect(Collectors.toMap(ListConfigEntity::getResourceCode, ListConfigEntity::getMenuCode,
                (left, right) -> left));
        Map<String, SystemMenuEntity> pageByCode = menuMapper.selectList(
                new LambdaQueryWrapper<SystemMenuEntity>()
                    .eq(SystemMenuEntity::getMenuType, "menu"))
            .stream()
            .collect(Collectors.toMap(SystemMenuEntity::getMenuCode, menu -> menu, (left, right) -> left));
        Map<Long, Map<String, List<SystemFeatureEntity>>> featuresByPageAndCode = loadFeatures();

        Integer filled = transactionTemplate.execute(status -> backfill(configs,
            menuCodeByResource, pageByCode, featuresByPageAndCode));
        if (filled != null && filled > 0) {
            log.info("表单提交功能键回填完成：{} 张表单已切换到页面功能", filled);
        }
    }

    private Integer backfill(List<FormConfigEntity> configs,
                             Map<String, String> menuCodeByResource,
                             Map<String, SystemMenuEntity> pageByCode,
                             Map<Long, Map<String, List<SystemFeatureEntity>>> featuresByPageAndCode) {
        int filled = 0;
        for (FormConfigEntity config : configs) {
            String menuCode = config.getResourceCode() == null
                ? null : menuCodeByResource.get(config.getResourceCode());
            SystemMenuEntity page = menuCode == null ? null : pageByCode.get(menuCode);
            if (page == null) {
                log.warn("表单 {} 找不到所属页面，保留旧权限码 {}", config.getFormKey(),
                    config.getSubmitPermission());
                continue;
            }
            List<SystemFeatureEntity> features = featuresByPageAndCode
                .getOrDefault(page.getId(), Map.of())
                .getOrDefault(config.getSubmitPermission(), List.of());
            String keys = features.stream()
                .map(SystemFeatureEntity::getFeatureKey)
                .filter(key -> key != null && !key.isBlank())
                .distinct()
                .collect(Collectors.joining(","));
            if (keys.isBlank()) {
                log.warn("表单 {} 在页面 {} 找不到权限码 {} 对应的功能，保留旧码", config.getFormKey(),
                    menuCode, config.getSubmitPermission());
                continue;
            }
            config.setSubmitFeatureKeys(keys);
            formConfigMapper.updateById(config);
            filled++;
        }
        return filled;
    }

    private Map<Long, Map<String, List<SystemFeatureEntity>>> loadFeatures() {
        Map<Long, Map<String, List<SystemFeatureEntity>>> result = new HashMap<>();
        featureMapper.selectList(new LambdaQueryWrapper<SystemFeatureEntity>()
                .eq(SystemFeatureEntity::getStatus, CommonStatus.ACTIVE))
            .stream()
            .filter(feature -> feature.getLegacyPermissionCode() != null
                && !feature.getLegacyPermissionCode().isBlank()
                && feature.getFeatureKey() != null && !feature.getFeatureKey().isBlank())
            .sorted(Comparator.comparing(SystemFeatureEntity::getId))
            .forEach(feature -> result
                .computeIfAbsent(feature.getPageMenuId(), key -> new HashMap<>())
                .computeIfAbsent(feature.getLegacyPermissionCode(), key -> new java.util.ArrayList<>())
                .add(feature));
        return result;
    }
}
