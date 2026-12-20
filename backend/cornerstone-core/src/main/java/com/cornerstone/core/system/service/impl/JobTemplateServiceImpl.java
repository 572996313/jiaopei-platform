package com.cornerstone.core.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.auth.context.AuthContext;
import com.cornerstone.core.auth.domain.RoleEntity;
import com.cornerstone.core.auth.mapper.RoleMapper;
import com.cornerstone.core.auth.scope.DataScopeLevel;
import com.cornerstone.core.auth.scope.RoleDataScopeDimension;
import com.cornerstone.core.auth.scope.RoleDataScopeLevel;
import com.cornerstone.core.auth.scope.RoleSchemeResolution;
import com.cornerstone.core.auth.service.AuthApplicationService;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.system.domain.SystemFeatureEntity;
import com.cornerstone.core.system.domain.SystemJobTemplateEntity;
import com.cornerstone.core.system.domain.SystemJobTemplateItemEntity;
import com.cornerstone.core.system.domain.SystemJobTemplateScopeEntity;
import com.cornerstone.core.system.domain.SystemMenuEntity;
import com.cornerstone.core.system.domain.SystemRoleMenuEntity;
import com.cornerstone.core.system.dto.JobTemplateSaveRequest;
import com.cornerstone.core.system.dto.JobTemplateScopeOptionView;
import com.cornerstone.core.system.dto.JobTemplateScopeSave;
import com.cornerstone.core.system.dto.JobTemplateScopeView;
import com.cornerstone.core.system.dto.JobTemplateView;
import com.cornerstone.core.system.dto.RoleDataScopeUpdate;
import com.cornerstone.core.system.feature.FeatureGrantService;
import com.cornerstone.core.system.mapper.SystemFeatureMapper;
import com.cornerstone.core.system.mapper.SystemJobTemplateItemMapper;
import com.cornerstone.core.system.mapper.SystemJobTemplateMapper;
import com.cornerstone.core.system.mapper.SystemJobTemplateScopeMapper;
import com.cornerstone.core.system.mapper.SystemMenuMapper;
import com.cornerstone.core.system.mapper.SystemRoleMenuMapper;
import com.cornerstone.core.system.service.ActionCatalogService;
import com.cornerstone.core.system.service.JobTemplateService;
import com.cornerstone.core.system.service.RoleDataScopeService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class JobTemplateServiceImpl implements JobTemplateService {

    private static final String ACTIVE = "active";
    private static final String DISABLED = "disabled";
    private static final String PORTAL_ADMIN = "admin";
    private static final String TYPE_MENU = "menu";
    private static final String PLATFORM_ADMIN = "PLATFORM_ADMIN";
    private static final String PLATFORM_ADMIN_MENU_PERMISSION = "system:menu:manage";
    private static final String PLATFORM_ROOT_MENU_CODE = "system";

    private final SystemJobTemplateMapper templateMapper;
    private final SystemJobTemplateItemMapper itemMapper;
    private final SystemJobTemplateScopeMapper scopeMapper;
    private final SystemMenuMapper menuMapper;
    private final SystemRoleMenuMapper roleMenuMapper;
    private final SystemFeatureMapper featureMapper;
    private final RoleMapper roleMapper;
    private final ActionCatalogService actionCatalogService;
    private final FeatureGrantService featureGrantService;
    private final RoleDataScopeService roleDataScopeService;
    private final List<RoleDataScopeDimension> dimensions;
    private final AuthApplicationService authApplicationService;

    public JobTemplateServiceImpl(SystemJobTemplateMapper templateMapper,
                                  SystemJobTemplateItemMapper itemMapper,
                                  SystemJobTemplateScopeMapper scopeMapper,
                                  SystemMenuMapper menuMapper,
                                  SystemRoleMenuMapper roleMenuMapper,
                                  SystemFeatureMapper featureMapper,
                                  RoleMapper roleMapper,
                                  ActionCatalogService actionCatalogService,
                                  FeatureGrantService featureGrantService,
                                  RoleDataScopeService roleDataScopeService,
                                  List<RoleDataScopeDimension> dimensions,
                                  AuthApplicationService authApplicationService) {
        this.templateMapper = templateMapper;
        this.itemMapper = itemMapper;
        this.scopeMapper = scopeMapper;
        this.menuMapper = menuMapper;
        this.roleMenuMapper = roleMenuMapper;
        this.featureMapper = featureMapper;
        this.roleMapper = roleMapper;
        this.actionCatalogService = actionCatalogService;
        this.featureGrantService = featureGrantService;
        this.roleDataScopeService = roleDataScopeService;
        this.dimensions = dimensions == null ? List.of() : dimensions;
        this.authApplicationService = authApplicationService;
    }

    @Override
    public List<JobTemplateView> list() {
        List<SystemJobTemplateEntity> templates = templateMapper.selectList(
                new LambdaQueryWrapper<SystemJobTemplateEntity>()
                    .orderByAsc(SystemJobTemplateEntity::getSortNo)
                    .orderByAsc(SystemJobTemplateEntity::getId))
            .stream()
            .sorted(Comparator
                .comparingInt((SystemJobTemplateEntity template) ->
                    template.getSortNo() == null ? 0 : template.getSortNo())
                .thenComparing(SystemJobTemplateEntity::getId, Comparator.nullsLast(Long::compareTo)))
            .toList();
        if (templates.isEmpty()) {
            return List.of();
        }
        List<Long> templateIds = templates.stream().map(SystemJobTemplateEntity::getId).toList();
        Map<Long, List<SystemJobTemplateItemEntity>> itemsByTemplate = itemMapper.selectList(
                new LambdaQueryWrapper<SystemJobTemplateItemEntity>()
                    .in(SystemJobTemplateItemEntity::getTemplateId, templateIds))
            .stream()
            .collect(Collectors.groupingBy(SystemJobTemplateItemEntity::getTemplateId));
        Map<Long, List<SystemJobTemplateScopeEntity>> scopesByTemplate = scopeMapper.selectList(
                new LambdaQueryWrapper<SystemJobTemplateScopeEntity>()
                    .in(SystemJobTemplateScopeEntity::getTemplateId, templateIds))
            .stream()
            .collect(Collectors.groupingBy(SystemJobTemplateScopeEntity::getTemplateId));
        Map<String, RoleDataScopeDimension> dimensionByKey = dimensionByKey();
        List<JobTemplateView> result = new ArrayList<>();
        for (SystemJobTemplateEntity template : templates) {
            result.add(toView(template,
                itemsByTemplate.getOrDefault(template.getId(), List.of()),
                scopesByTemplate.getOrDefault(template.getId(), List.of()),
                dimensionByKey));
        }
        return result;
    }

    @Override
    public JobTemplateView detail(Long id) {
        SystemJobTemplateEntity template = requireTemplate(id);
        return toView(template, itemsOf(template.getId()), scopesOf(template.getId()), dimensionByKey());
    }

    @Override
    public List<JobTemplateScopeOptionView> scopeOptions() {
        return dimensions.stream()
            .sorted(Comparator.comparingInt(RoleDataScopeDimension::order))
            .map(dimension -> new JobTemplateScopeOptionView(
                dimension.dimensionKey(),
                dimension.dimensionLabel(),
                (dimension.levels() == null ? List.<RoleDataScopeLevel>of() : dimension.levels()).stream()
                    .filter(level -> !Boolean.TRUE.equals(level.requiresValues()))
                    .toList()))
            .filter(option -> !option.levels().isEmpty())
            .toList();
    }

    @Override
    @Transactional
    public JobTemplateView create(JobTemplateSaveRequest request) {
        ResolvedTemplate resolved = resolveRequest(request, null);
        SystemJobTemplateEntity entity = new SystemJobTemplateEntity();
        entity.setTemplateCode(resolved.templateCode());
        entity.setTemplateName(resolved.templateName());
        entity.setDescription(resolved.description());
        entity.setBuiltIn(Boolean.FALSE);
        entity.setSortNo(resolved.sortNo());
        entity.setStatus(resolved.status());
        entity.setRemark(resolved.remark());
        entity.setDeleted(Boolean.FALSE);
        try {
            templateMapper.insert(entity);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "模板编码已存在：" + entity.getTemplateCode());
        }
        replaceItems(entity.getId(), resolved.menuIds(), resolved.featureIds());
        replaceScopes(entity.getId(), resolved.scopes());
        return detail(entity.getId());
    }

    @Override
    @Transactional
    public JobTemplateView update(Long id, JobTemplateSaveRequest request) {
        SystemJobTemplateEntity entity = requireTemplate(id);
        ResolvedTemplate resolved = resolveRequest(request, id);
        entity.setTemplateCode(resolved.templateCode());
        entity.setTemplateName(resolved.templateName());
        entity.setDescription(resolved.description());
        entity.setSortNo(resolved.sortNo());
        entity.setStatus(resolved.status());
        entity.setRemark(resolved.remark());
        try {
            templateMapper.updateById(entity);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "模板编码已存在：" + entity.getTemplateCode());
        }
        replaceItems(id, resolved.menuIds(), resolved.featureIds());
        replaceScopes(id, resolved.scopes());
        return detail(id);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        SystemJobTemplateEntity entity = requireTemplate(id);
        if (Boolean.TRUE.equals(entity.getBuiltIn())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "内置岗位模板不允许删除；如不再使用请停用");
        }
        itemMapper.physicalDeleteByTemplateId(id);
        scopeMapper.physicalDeleteByTemplateId(id);
        templateMapper.physicalDeleteById(id);
    }

    @Override
    @Transactional
    public void applyToRole(Long roleId, Long templateId, Long institutionId) {
        RoleEntity role = requireRole(roleId);
        assertCanModifyRole(role);
        SystemJobTemplateEntity template = requireTemplate(templateId);
        if (!ACTIVE.equalsIgnoreCase(template.getStatus())) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "岗位模板已停用，不能套用：" + template.getTemplateName());
        }
        List<SystemJobTemplateItemEntity> items = itemsOf(templateId);
        List<Long> templateMenuIds = itemIds(items, SystemJobTemplateItemEntity.TYPE_MENU);
        List<Long> templateFeatureIds = itemIds(items, SystemJobTemplateItemEntity.TYPE_FEATURE);

        Map<Long, SystemMenuEntity> menuById = menuMapper.selectList(
                new LambdaQueryWrapper<SystemMenuEntity>())
            .stream()
            .collect(Collectors.toMap(SystemMenuEntity::getId, Function.identity(), (left, right) -> left));
        validateTemplateMenus(templateMenuIds, menuById);
        Map<Long, SystemFeatureEntity> featureById = validateTemplateFeatures(
            templateFeatureIds, templateMenuIds);

        Set<Long> managedMenuIds = actionCatalogService.managedMenuIds();
        Set<Long> existingMenuIds = new LinkedHashSet<>(getRoleMenuIds(roleId));
        Set<Long> desiredMenuIds = new LinkedHashSet<>();
        // 目录之外的既有权（如小程序端节点）界面看不到，套用模板时原样保留，避免静默收权
        for (Long menuId : existingMenuIds) {
            if (!managedMenuIds.contains(menuId)) {
                desiredMenuIds.add(menuId);
            }
        }
        Map<Long, Long> pageIdByGrant = actionCatalogService.pageMenuIdByGrantMenuId();
        for (Long menuId : templateMenuIds) {
            desiredMenuIds.add(menuId);
            SystemMenuEntity menu = menuById.get(menuId);
            Long pageId = menu != null && TYPE_MENU.equals(menu.getMenuType()) && PORTAL_ADMIN.equals(menu.getPortal())
                ? menuId
                : pageIdByGrant.get(menuId);
            if (pageId != null) {
                desiredMenuIds.add(pageId);
                addAncestors(pageId, menuById, desiredMenuIds);
            }
            addAncestors(menuId, menuById, desiredMenuIds);
        }
        Set<Long> addedMenuIds = new LinkedHashSet<>(desiredMenuIds);
        addedMenuIds.removeAll(existingMenuIds);
        requirePlatformSubtreePermission(addedMenuIds, menuById);

        for (Long featureId : templateFeatureIds) {
            SystemFeatureEntity feature = featureById.get(featureId);
            if (feature == null || !desiredMenuIds.contains(feature.getPageMenuId())) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "岗位模板引用的功能所属页面未包含在模板中，请先维护岗位模板");
            }
        }
        Set<Long> existingFeatureIds = new LinkedHashSet<>(featureGrantService.roleFeatureIds(roleId));
        Set<Long> finalFeatureIds = new LinkedHashSet<>(templateFeatureIds);

        roleMenuMapper.physicalDeleteByRoleId(roleId);
        for (Long menuId : desiredMenuIds) {
            SystemRoleMenuEntity relation = new SystemRoleMenuEntity();
            relation.setRoleId(roleId);
            relation.setMenuId(menuId);
            relation.setDeleted(Boolean.FALSE);
            roleMenuMapper.insert(relation);
        }
        featureGrantService.replaceRoleFeatures(roleId, finalFeatureIds);

        // 数据范围：模板定义整个角色在各维度上的档位；模板没写的维度按企业级（不限制）处理
        RoleSchemeResolution scheme = roleDataScopeService.describeScheme(roleId, null);
        Map<String, String> templateLevelByDimension = scopesOf(templateId).stream()
            .collect(Collectors.toMap(SystemJobTemplateScopeEntity::getDimensionKey,
                SystemJobTemplateScopeEntity::getScopeLevel, (left, right) -> left));
        List<RoleDataScopeUpdate> scopeUpdates = new ArrayList<>();
        for (RoleDataScopeDimension dimension : dimensions.stream()
            .sorted(Comparator.comparingInt(RoleDataScopeDimension::order))
            .toList()) {
            if (!scheme.applies(dimension.dimensionKey())) {
                continue;
            }
            String level = templateLevelByDimension.getOrDefault(dimension.dimensionKey(), DataScopeLevel.ALL);
            scopeUpdates.add(new RoleDataScopeUpdate(dimension.dimensionKey(), level, List.of()));
        }
        if (!scopeUpdates.isEmpty()) {
            roleDataScopeService.replace(roleId, institutionId, scopeUpdates);
        }

        if (!desiredMenuIds.equals(existingMenuIds) || !finalFeatureIds.equals(existingFeatureIds)) {
            authApplicationService.invalidateUserSessionsByRole(roleId);
        }
    }

    // ---- 校验与解析 ----

    private ResolvedTemplate resolveRequest(JobTemplateSaveRequest request, Long selfId) {
        String templateCode = requireText(request.templateCode(), "模板编码不能为空");
        String templateName = requireText(request.templateName(), "模板名称不能为空");
        Long duplicated = templateMapper.selectCount(new LambdaQueryWrapper<SystemJobTemplateEntity>()
            .eq(SystemJobTemplateEntity::getTemplateCode, templateCode)
            .ne(selfId != null, SystemJobTemplateEntity::getId, selfId));
        if (duplicated != null && duplicated > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "模板编码已存在：" + templateCode);
        }
        List<Long> menuIds = normalizeIds(request.menuIds());
        Map<Long, SystemMenuEntity> menuById = menuIds.isEmpty()
            ? Map.of()
            : menuMapper.selectBatchIds(menuIds).stream()
                .collect(Collectors.toMap(SystemMenuEntity::getId, Function.identity(), (left, right) -> left));
        if (menuById.size() != menuIds.size()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "模板包含的页面或菜单不存在，请刷新后重试");
        }
        for (SystemMenuEntity menu : menuById.values()) {
            if (!PORTAL_ADMIN.equals(menu.getPortal())) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "模板只能包含管理后台的页面或菜单：" + menu.getMenuName());
            }
        }
        List<Long> featureIds = normalizeIds(request.featureIds());
        Map<Long, SystemFeatureEntity> featureById = featureIds.isEmpty()
            ? Map.of()
            : featureMapper.selectBatchIds(featureIds).stream()
                .collect(Collectors.toMap(SystemFeatureEntity::getId, Function.identity(), (left, right) -> left));
        if (featureById.size() != featureIds.size()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "模板包含的页面功能不存在，请刷新后重试");
        }
        Set<Long> menuIdSet = new LinkedHashSet<>(menuIds);
        for (SystemFeatureEntity feature : featureById.values()) {
            if (!menuIdSet.contains(feature.getPageMenuId())) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "功能「" + feature.getFeatureName() + "」所属页面未包含在模板中，请先勾选对应页面");
            }
        }
        Map<String, RoleDataScopeDimension> dimensionByKey = dimensionByKey();
        List<ResolvedScope> scopes = new ArrayList<>();
        Set<String> seenDimensions = new LinkedHashSet<>();
        if (request.scopes() != null) {
            for (JobTemplateScopeSave scope : request.scopes()) {
                if (scope == null) {
                    continue;
                }
                String dimensionKey = requireText(scope.dimensionKey(), "数据范围维度不能为空")
                    .toUpperCase(Locale.ROOT);
                if (!seenDimensions.add(dimensionKey)) {
                    throw new BusinessException(ResultCode.BAD_REQUEST, "数据范围维度重复：" + dimensionKey);
                }
                RoleDataScopeDimension dimension = dimensionByKey.get(dimensionKey);
                if (dimension == null) {
                    throw new BusinessException(ResultCode.BAD_REQUEST, "未知的数据范围维度：" + dimensionKey);
                }
                String level = requireText(scope.scopeLevel(), "数据范围档位不能为空").toUpperCase(Locale.ROOT);
                RoleDataScopeLevel matched = dimension.levels() == null ? null
                    : dimension.levels().stream()
                        .filter(item -> level.equals(item.code()))
                        .findFirst().orElse(null);
                if (matched == null) {
                    throw new BusinessException(ResultCode.BAD_REQUEST,
                        "维度「" + dimension.dimensionLabel() + "」不支持该数据范围档位：" + level);
                }
                if (Boolean.TRUE.equals(matched.requiresValues()) || DataScopeLevel.requiresValues(level)) {
                    throw new BusinessException(ResultCode.BAD_REQUEST,
                        "岗位模板的数据范围只支持不需要选择节点的档位；自定义范围请在套用后到「配置数据范围」里补充");
                }
                scopes.add(new ResolvedScope(dimensionKey, level));
            }
        }
        String status = normalizeStatus(request.status());
        return new ResolvedTemplate(templateCode, templateName, trimToNull(request.description()),
            request.sortNo() == null ? 0 : request.sortNo(), status, trimToNull(request.remark()),
            menuIds, featureIds, scopes);
    }

    private void validateTemplateMenus(List<Long> templateMenuIds, Map<Long, SystemMenuEntity> menuById) {
        for (Long menuId : templateMenuIds) {
            SystemMenuEntity menu = menuById.get(menuId);
            if (menu == null || !PORTAL_ADMIN.equals(menu.getPortal())) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "岗位模板引用的页面或菜单已不存在，请先维护岗位模板");
            }
        }
    }

    private Map<Long, SystemFeatureEntity> validateTemplateFeatures(List<Long> templateFeatureIds,
                                                                    List<Long> templateMenuIds) {
        if (templateFeatureIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, SystemFeatureEntity> featureById = featureMapper.selectBatchIds(templateFeatureIds).stream()
            .collect(Collectors.toMap(SystemFeatureEntity::getId, Function.identity(), (left, right) -> left));
        if (featureById.size() != templateFeatureIds.size()) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "岗位模板引用的页面功能已不存在，请先维护岗位模板");
        }
        Set<Long> menuIdSet = new LinkedHashSet<>(templateMenuIds);
        for (SystemFeatureEntity feature : featureById.values()) {
            if (!menuIdSet.contains(feature.getPageMenuId())) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "岗位模板引用的功能「" + feature.getFeatureName() + "」所属页面未包含在模板中，请先维护岗位模板");
            }
        }
        return featureById;
    }

    private void requirePlatformSubtreePermission(Set<Long> addedMenuIds,
                                                  Map<Long, SystemMenuEntity> menuById) {
        if (addedMenuIds.isEmpty() || AuthContext.hasPermission(PLATFORM_ADMIN_MENU_PERMISSION)) {
            return;
        }
        for (Long menuId : addedMenuIds) {
            SystemMenuEntity current = menuById.get(menuId);
            Set<Long> visited = new LinkedHashSet<>();
            while (current != null && visited.add(current.getId())) {
                if (PLATFORM_ROOT_MENU_CODE.equals(current.getMenuCode())) {
                    throw new BusinessException(ResultCode.FORBIDDEN,
                        "「系统设置」下的页面只能由平台管理员授权");
                }
                current = current.getParentId() == null ? null : menuById.get(current.getParentId());
            }
        }
    }

    private void assertCanModifyRole(RoleEntity role) {
        if (!PLATFORM_ADMIN.equalsIgnoreCase(role.getRoleCode())) {
            return;
        }
        boolean isPlatformAdmin = AuthContext.currentUser()
            .map(user -> user.roles() != null && user.roles().contains(PLATFORM_ADMIN))
            .orElse(true);
        if (!isPlatformAdmin) {
            throw new BusinessException(ResultCode.FORBIDDEN, "只有平台管理员可以修改平台管理员角色");
        }
    }

    private void addAncestors(Long menuId, Map<Long, SystemMenuEntity> menuById, Set<Long> target) {
        SystemMenuEntity current = menuById.get(menuId);
        Set<Long> visited = new LinkedHashSet<>();
        while (current != null && current.getParentId() != null && visited.add(current.getId())) {
            Long parentId = current.getParentId();
            target.add(parentId);
            current = menuById.get(parentId);
        }
    }

    // ---- 存储辅助 ----

    private void replaceItems(Long templateId, List<Long> menuIds, List<Long> featureIds) {
        itemMapper.physicalDeleteByTemplateId(templateId);
        for (Long menuId : menuIds) {
            insertItem(templateId, SystemJobTemplateItemEntity.TYPE_MENU, menuId);
        }
        for (Long featureId : featureIds) {
            insertItem(templateId, SystemJobTemplateItemEntity.TYPE_FEATURE, featureId);
        }
    }

    private void insertItem(Long templateId, String itemType, Long itemId) {
        SystemJobTemplateItemEntity item = new SystemJobTemplateItemEntity();
        item.setTemplateId(templateId);
        item.setItemType(itemType);
        item.setItemId(itemId);
        item.setDeleted(Boolean.FALSE);
        itemMapper.insert(item);
    }

    private void replaceScopes(Long templateId, List<ResolvedScope> scopes) {
        scopeMapper.physicalDeleteByTemplateId(templateId);
        for (ResolvedScope scope : scopes) {
            SystemJobTemplateScopeEntity entity = new SystemJobTemplateScopeEntity();
            entity.setTemplateId(templateId);
            entity.setDimensionKey(scope.dimensionKey());
            entity.setScopeLevel(scope.scopeLevel());
            entity.setDeleted(Boolean.FALSE);
            scopeMapper.insert(entity);
        }
    }

    private List<SystemJobTemplateItemEntity> itemsOf(Long templateId) {
        return itemMapper.selectList(new LambdaQueryWrapper<SystemJobTemplateItemEntity>()
            .eq(SystemJobTemplateItemEntity::getTemplateId, templateId));
    }

    private List<SystemJobTemplateScopeEntity> scopesOf(Long templateId) {
        return scopeMapper.selectList(new LambdaQueryWrapper<SystemJobTemplateScopeEntity>()
            .eq(SystemJobTemplateScopeEntity::getTemplateId, templateId));
    }

    private List<Long> itemIds(List<SystemJobTemplateItemEntity> items, String itemType) {
        return items.stream()
            .filter(item -> itemType.equals(item.getItemType()))
            .map(SystemJobTemplateItemEntity::getItemId)
            .filter(Objects::nonNull)
            .distinct()
            .toList();
    }

    private List<Long> getRoleMenuIds(Long roleId) {
        return roleMenuMapper.selectList(new LambdaQueryWrapper<SystemRoleMenuEntity>()
                .eq(SystemRoleMenuEntity::getRoleId, roleId))
            .stream()
            .map(SystemRoleMenuEntity::getMenuId)
            .toList();
    }

    private JobTemplateView toView(SystemJobTemplateEntity template,
                                   List<SystemJobTemplateItemEntity> items,
                                   List<SystemJobTemplateScopeEntity> scopes,
                                   Map<String, RoleDataScopeDimension> dimensionByKey) {
        List<JobTemplateScopeView> scopeViews = scopes.stream()
            .sorted(Comparator.comparingInt(scope -> dimensionOrder(dimensionByKey.get(scope.getDimensionKey()))))
            .map(scope -> {
                RoleDataScopeDimension dimension = dimensionByKey.get(scope.getDimensionKey());
                String dimensionLabel = dimension == null
                    ? scope.getDimensionKey()
                    : dimension.dimensionLabel();
                return new JobTemplateScopeView(
                    scope.getDimensionKey(),
                    dimensionLabel,
                    scope.getScopeLevel(),
                    levelLabel(dimension, scope.getScopeLevel()));
            })
            .toList();
        return new JobTemplateView(
            template.getId(),
            template.getTemplateCode(),
            template.getTemplateName(),
            template.getDescription(),
            template.getBuiltIn(),
            template.getSortNo(),
            template.getStatus(),
            template.getRemark(),
            itemIds(items, SystemJobTemplateItemEntity.TYPE_MENU),
            itemIds(items, SystemJobTemplateItemEntity.TYPE_FEATURE),
            scopeViews
        );
    }

    private int dimensionOrder(RoleDataScopeDimension dimension) {
        return dimension == null ? Integer.MAX_VALUE : dimension.order();
    }

    private String levelLabel(RoleDataScopeDimension dimension, String level) {
        if (dimension != null && dimension.levels() != null) {
            for (RoleDataScopeLevel item : dimension.levels()) {
                if (level.equals(item.code()) && item.label() != null && !item.label().isBlank()) {
                    return item.label();
                }
            }
        }
        return DataScopeLevel.defaultLabel(level);
    }

    private Map<String, RoleDataScopeDimension> dimensionByKey() {
        Map<String, RoleDataScopeDimension> result = new LinkedHashMap<>();
        for (RoleDataScopeDimension dimension : dimensions) {
            result.putIfAbsent(dimension.dimensionKey(), dimension);
        }
        return result;
    }

    private SystemJobTemplateEntity requireTemplate(Long id) {
        SystemJobTemplateEntity entity = id == null ? null : templateMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "岗位模板不存在：" + id);
        }
        return entity;
    }

    private RoleEntity requireRole(Long roleId) {
        RoleEntity role = roleId == null ? null : roleMapper.selectById(roleId);
        if (role == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "角色不存在：" + roleId);
        }
        return role;
    }

    private List<Long> normalizeIds(List<Long> ids) {
        if (ids == null) {
            return List.of();
        }
        return ids.stream()
            .filter(Objects::nonNull)
            .distinct()
            .toList();
    }

    private String normalizeStatus(String status) {
        String normalized = trimToNull(status);
        if (normalized == null) {
            return ACTIVE;
        }
        String value = normalized.toLowerCase(Locale.ROOT);
        if (!ACTIVE.equals(value) && !DISABLED.equals(value)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "模板状态只能是 active 或 disabled");
        }
        return value;
    }

    private String requireText(String value, String message) {
        String normalized = trimToNull(value);
        if (normalized == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, message);
        }
        return normalized;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private record ResolvedScope(String dimensionKey, String scopeLevel) {
    }

    private record ResolvedTemplate(
        String templateCode,
        String templateName,
        String description,
        Integer sortNo,
        String status,
        String remark,
        List<Long> menuIds,
        List<Long> featureIds,
        List<ResolvedScope> scopes
    ) {
    }
}
