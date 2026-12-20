package com.cornerstone.core.system.template;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.auth.scope.DataScopeLevel;
import com.cornerstone.core.auth.scope.RoleDataScopeDimension;
import com.cornerstone.core.auth.scope.RoleDataScopeLevel;
import com.cornerstone.core.common.status.CommonStatus;
import com.cornerstone.core.system.domain.SystemFeatureEntity;
import com.cornerstone.core.system.domain.SystemJobTemplateEntity;
import com.cornerstone.core.system.domain.SystemJobTemplateItemEntity;
import com.cornerstone.core.system.domain.SystemJobTemplateScopeEntity;
import com.cornerstone.core.system.domain.SystemMenuEntity;
import com.cornerstone.core.system.mapper.SystemFeatureMapper;
import com.cornerstone.core.system.mapper.SystemJobTemplateItemMapper;
import com.cornerstone.core.system.mapper.SystemJobTemplateMapper;
import com.cornerstone.core.system.mapper.SystemJobTemplateScopeMapper;
import com.cornerstone.core.system.mapper.SystemMenuMapper;
import java.util.ArrayList;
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
 * 启动引导：把各业务模块贡献的内置岗位模板写入模板表。
 *
 * <p>顺序固定：{@code FeatureBootstrap}(100) 先建功能，{@code JobTemplateFeatureRegistrar}(150)
 * 再补岗位模板功能与接口绑定，本引导器(200)最后按模板编码幂等种入内置模板。
 * 已存在的模板（含管理员改过的）一律跳过，不覆盖现场配置。</p>
 */
@Slf4j
@Component
@Order(200)
public class JobTemplateBootstrap implements ApplicationRunner {

    private static final String PORTAL_ADMIN = "admin";
    private static final String TYPE_MENU = "menu";

    private final List<JobTemplateContributor> contributors;
    private final SystemJobTemplateMapper templateMapper;
    private final SystemJobTemplateItemMapper itemMapper;
    private final SystemJobTemplateScopeMapper scopeMapper;
    private final SystemMenuMapper menuMapper;
    private final SystemFeatureMapper featureMapper;
    private final List<RoleDataScopeDimension> dimensions;
    private final TransactionTemplate transactionTemplate;

    public JobTemplateBootstrap(List<JobTemplateContributor> contributors,
                                SystemJobTemplateMapper templateMapper,
                                SystemJobTemplateItemMapper itemMapper,
                                SystemJobTemplateScopeMapper scopeMapper,
                                SystemMenuMapper menuMapper,
                                SystemFeatureMapper featureMapper,
                                List<RoleDataScopeDimension> dimensions,
                                TransactionTemplate transactionTemplate) {
        this.contributors = contributors == null ? List.of() : contributors;
        this.templateMapper = templateMapper;
        this.itemMapper = itemMapper;
        this.scopeMapper = scopeMapper;
        this.menuMapper = menuMapper;
        this.featureMapper = featureMapper;
        this.dimensions = dimensions == null ? List.of() : dimensions;
        this.transactionTemplate = transactionTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<JobTemplateContributor.JobTemplateSeed> seeds = new ArrayList<>();
        for (JobTemplateContributor contributor : contributors) {
            if (contributor.templates() != null) {
                seeds.addAll(contributor.templates());
            }
        }
        if (seeds.isEmpty()) {
            return;
        }
        List<SystemMenuEntity> menus = menuMapper.selectList(new LambdaQueryWrapper<SystemMenuEntity>()
            .eq(SystemMenuEntity::getPortal, PORTAL_ADMIN));
        Map<String, Long> menuIdByCode = menus.stream()
            .filter(menu -> TYPE_MENU.equals(menu.getMenuType()))
            .collect(Collectors.toMap(SystemMenuEntity::getMenuCode, SystemMenuEntity::getId,
                (left, right) -> left, LinkedHashMap::new));
        Map<String, Long> featureIdByKey = featureMapper.selectList(
                new LambdaQueryWrapper<SystemFeatureEntity>())
            .stream()
            .filter(feature -> feature.getFeatureKey() != null)
            .collect(Collectors.toMap(SystemFeatureEntity::getFeatureKey, SystemFeatureEntity::getId,
                (left, right) -> left, LinkedHashMap::new));
        Map<String, RoleDataScopeDimension> dimensionByKey = dimensions.stream()
            .collect(Collectors.toMap(RoleDataScopeDimension::dimensionKey, Function.identity(),
                (left, right) -> left, LinkedHashMap::new));

        int created = 0;
        for (JobTemplateContributor.JobTemplateSeed seed : seeds) {
            if (seed.code() == null || seed.code().isBlank()) {
                continue;
            }
            Long existing = templateMapper.selectCount(new LambdaQueryWrapper<SystemJobTemplateEntity>()
                .eq(SystemJobTemplateEntity::getTemplateCode, seed.code().trim()));
            if (existing != null && existing > 0) {
                continue;
            }
            List<Long> menuIds = resolveMenuIds(seed, menuIdByCode);
            List<Long> featureIds = resolveFeatureIds(seed, featureIdByKey);
            List<JobTemplateContributor.JobTemplateScopeSeed> scopes =
                resolveScopes(seed, dimensionByKey);
            Boolean done = transactionTemplate.execute(status -> {
                SystemJobTemplateEntity entity = new SystemJobTemplateEntity();
                entity.setTemplateCode(seed.code().trim());
                entity.setTemplateName(seed.name());
                entity.setDescription(seed.description());
                entity.setBuiltIn(Boolean.TRUE);
                entity.setSortNo(seed.sortNo() == null ? 0 : seed.sortNo());
                entity.setStatus(CommonStatus.ACTIVE);
                entity.setDeleted(Boolean.FALSE);
                templateMapper.insert(entity);
                for (Long menuId : menuIds) {
                    insertItem(entity.getId(), SystemJobTemplateItemEntity.TYPE_MENU, menuId);
                }
                for (Long featureId : featureIds) {
                    insertItem(entity.getId(), SystemJobTemplateItemEntity.TYPE_FEATURE, featureId);
                }
                for (JobTemplateContributor.JobTemplateScopeSeed scope : scopes) {
                    SystemJobTemplateScopeEntity scopeEntity = new SystemJobTemplateScopeEntity();
                    scopeEntity.setTemplateId(entity.getId());
                    scopeEntity.setDimensionKey(scope.dimensionKey());
                    scopeEntity.setScopeLevel(scope.scopeLevel());
                    scopeEntity.setDeleted(Boolean.FALSE);
                    scopeMapper.insert(scopeEntity);
                }
                return Boolean.TRUE;
            });
            if (Boolean.TRUE.equals(done)) {
                created++;
            }
        }
        if (created > 0) {
            log.info("内置岗位模板初始化完成：新增 {} 个模板", created);
        }
    }

    private List<Long> resolveMenuIds(JobTemplateContributor.JobTemplateSeed seed,
                                      Map<String, Long> menuIdByCode) {
        Set<Long> ids = new LinkedHashSet<>();
        if (seed.menuCodes() == null) {
            return List.of();
        }
        for (String code : seed.menuCodes()) {
            Long menuId = code == null ? null : menuIdByCode.get(code.trim());
            if (menuId == null) {
                log.warn("内置岗位模板「{}」引用的页面菜单不存在，已跳过：{}", seed.code(), code);
                continue;
            }
            ids.add(menuId);
        }
        return new ArrayList<>(ids);
    }

    private List<Long> resolveFeatureIds(JobTemplateContributor.JobTemplateSeed seed,
                                         Map<String, Long> featureIdByKey) {
        Set<Long> ids = new LinkedHashSet<>();
        if (seed.featureKeys() == null) {
            return List.of();
        }
        for (String key : seed.featureKeys()) {
            Long featureId = key == null ? null : featureIdByKey.get(key.trim());
            if (featureId == null) {
                log.warn("内置岗位模板「{}」引用的页面功能不存在，已跳过：{}", seed.code(), key);
                continue;
            }
            ids.add(featureId);
        }
        return new ArrayList<>(ids);
    }

    private List<JobTemplateContributor.JobTemplateScopeSeed> resolveScopes(
        JobTemplateContributor.JobTemplateSeed seed,
        Map<String, RoleDataScopeDimension> dimensionByKey) {
        if (seed.scopes() == null) {
            return List.of();
        }
        Map<String, JobTemplateContributor.JobTemplateScopeSeed> resolved = new LinkedHashMap<>();
        for (JobTemplateContributor.JobTemplateScopeSeed scope : seed.scopes()) {
            if (scope == null || scope.dimensionKey() == null || scope.scopeLevel() == null) {
                continue;
            }
            RoleDataScopeDimension dimension = dimensionByKey.get(scope.dimensionKey().trim());
            if (dimension == null || !supportsNonCustomLevel(dimension, scope.scopeLevel().trim())) {
                log.warn("内置岗位模板「{}」的数据范围档位无效，已跳过：{}={}",
                    seed.code(), scope.dimensionKey(), scope.scopeLevel());
                continue;
            }
            resolved.putIfAbsent(scope.dimensionKey().trim(),
                new JobTemplateContributor.JobTemplateScopeSeed(
                    scope.dimensionKey().trim(), scope.scopeLevel().trim()));
        }
        return new ArrayList<>(resolved.values());
    }

    private boolean supportsNonCustomLevel(RoleDataScopeDimension dimension, String level) {
        if (!DataScopeLevel.isValid(level) || DataScopeLevel.requiresValues(level)) {
            return false;
        }
        List<RoleDataScopeLevel> levels = dimension.levels();
        return levels != null && levels.stream().anyMatch(item -> level.equals(item.code()));
    }

    private void insertItem(Long templateId, String itemType, Long itemId) {
        SystemJobTemplateItemEntity item = new SystemJobTemplateItemEntity();
        item.setTemplateId(templateId);
        item.setItemType(itemType);
        item.setItemId(itemId);
        item.setDeleted(Boolean.FALSE);
        itemMapper.insert(item);
    }
}
