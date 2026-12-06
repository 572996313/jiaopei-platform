package com.cornerstone.core.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.auth.context.AuthContext;
import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.auth.domain.RoleDataScopeSchemeDimEntity;
import com.cornerstone.core.auth.domain.RoleDataScopeSchemeEntity;
import com.cornerstone.core.auth.domain.RoleEntity;
import com.cornerstone.core.auth.mapper.RoleDataScopeSchemeDimMapper;
import com.cornerstone.core.auth.mapper.RoleDataScopeSchemeMapper;
import com.cornerstone.core.auth.mapper.RoleMapper;
import com.cornerstone.core.auth.scope.RoleDataScopeDimension;
import com.cornerstone.core.auth.scope.RoleSchemeAssignment;
import com.cornerstone.core.auth.scope.RoleSchemeResolution;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.system.domain.SystemMenuEntity;
import com.cornerstone.core.system.domain.SystemRoleMenuEntity;
import com.cornerstone.core.system.dto.RoleDataScopeDimensionView;
import com.cornerstone.core.system.dto.RoleDataScopeSchemeSaveRequest;
import com.cornerstone.core.system.dto.RoleDataScopeSchemeView;
import com.cornerstone.core.system.mapper.SystemMenuMapper;
import com.cornerstone.core.system.mapper.SystemRoleMenuMapper;
import com.cornerstone.core.system.service.RoleDataScopeSchemeService;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RoleDataScopeSchemeServiceImpl implements RoleDataScopeSchemeService {

    private static final String ACTIVE = "active";
    /** 「跟随端默认」的预览占位符：前端的空串会被请求参数清洗掉，用此非法方案编码传递意图 */
    public static final String DEFAULT_PREVIEW_CODE = "@default";
    /** 管理后台端标识；与 PortalResolver.ADMIN 一致，此处不反向依赖 auth.service 以免语义漂移 */
    private static final String PORTAL_ADMIN = "admin";
    private static final String PLATFORM_ADMIN_ROLE = "PLATFORM_ADMIN";

    private final RoleDataScopeSchemeMapper schemeMapper;
    private final RoleDataScopeSchemeDimMapper schemeDimMapper;
    private final RoleMapper roleMapper;
    private final SystemRoleMenuMapper roleMenuMapper;
    private final SystemMenuMapper menuMapper;
    /** 各业务模块注册的维度；决定方案里能勾选哪些维度 */
    private final List<RoleDataScopeDimension> dimensions;

    public RoleDataScopeSchemeServiceImpl(RoleDataScopeSchemeMapper schemeMapper,
                                          RoleDataScopeSchemeDimMapper schemeDimMapper,
                                          RoleMapper roleMapper,
                                          SystemRoleMenuMapper roleMenuMapper,
                                          SystemMenuMapper menuMapper,
                                          List<RoleDataScopeDimension> dimensions) {
        this.schemeMapper = schemeMapper;
        this.schemeDimMapper = schemeDimMapper;
        this.roleMapper = roleMapper;
        this.roleMenuMapper = roleMenuMapper;
        this.menuMapper = menuMapper;
        this.dimensions = dimensions;
    }

    @Override
    public List<RoleDataScopeSchemeView> list() {
        // 管理列表包含已停用方案，否则停用后就再也无法在界面重新启用
        return allSchemes().stream()
            .map(scheme -> toView(scheme, dimensionKeys(scheme.getId())))
            .toList();
    }

    @Override
    public List<RoleDataScopeDimensionView> dimensions() {
        return dimensions.stream()
            .sorted(Comparator.comparingInt(RoleDataScopeDimension::order))
            .map(dimension -> new RoleDataScopeDimensionView(
                dimension.dimensionKey(), dimension.dimensionLabel(), dimension.order()))
            .toList();
    }

    @Override
    @Transactional
    public RoleDataScopeSchemeView create(RoleDataScopeSchemeSaveRequest request) {
        requirePlatformAdmin();
        String code = normalizeCode(request.schemeCode());
        if (findActiveByCode(code) != null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "方案编码已存在：" + code);
        }
        String portal = normalizePortal(request.appliesPortal());
        boolean isDefault = Boolean.TRUE.equals(request.isDefault());
        List<String> keys = validateDimensionKeys(request.dimensionKeys());
        if (isDefault) {
            assertDefaultUnique(portal, null);
        }
        RoleDataScopeSchemeEntity entity = new RoleDataScopeSchemeEntity();
        entity.setSchemeCode(code);
        entity.setSchemeName(requireText(request.schemeName(), "方案名称不能为空"));
        entity.setAppliesPortal(portal);
        entity.setSchemeHint(normalizeNullable(request.schemeHint()));
        entity.setIsDefault(isDefault);
        entity.setIsSystem(Boolean.FALSE);
        entity.setStatus(defaultStatus(request.status()));
        entity.setSortOrder(request.sortOrder() == null ? 0 : request.sortOrder());
        entity.setDeleted(Boolean.FALSE);
        schemeMapper.insert(entity);
        replaceDimensions(entity.getId(), keys);
        return toView(entity, keys);
    }

    @Override
    @Transactional
    public RoleDataScopeSchemeView update(Long id, RoleDataScopeSchemeSaveRequest request) {
        requirePlatformAdmin();
        RoleDataScopeSchemeEntity entity = requireScheme(id);
        String portal = normalizePortal(request.appliesPortal());
        boolean isDefault = Boolean.TRUE.equals(request.isDefault());
        List<String> keys = validateDimensionKeys(request.dimensionKeys());
        if (isDefault) {
            assertDefaultUnique(portal, id);
        }
        // 方案编码创建后不可改：角色表按编码引用，改名会让存量角色失效
        entity.setSchemeName(requireText(request.schemeName(), "方案名称不能为空"));
        entity.setAppliesPortal(portal);
        entity.setSchemeHint(normalizeNullable(request.schemeHint()));
        entity.setIsDefault(isDefault);
        entity.setStatus(defaultStatus(request.status()));
        entity.setSortOrder(request.sortOrder() == null ? 0 : request.sortOrder());
        schemeMapper.updateById(entity);
        replaceDimensions(id, keys);
        return toView(entity, keys);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        requirePlatformAdmin();
        RoleDataScopeSchemeEntity entity = requireScheme(id);
        if (Boolean.TRUE.equals(entity.getIsSystem())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "系统内置方案不允许删除：" + entity.getSchemeName());
        }
        Long referenced = roleMapper.selectCount(new LambdaQueryWrapper<RoleEntity>()
            .eq(RoleEntity::getDataScopeScheme, entity.getSchemeCode()));
        if (referenced != null && referenced > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "仍有 " + referenced + " 个角色使用该方案，请先改为其他方案");
        }
        schemeDimMapper.physicalDeleteBySchemeId(id);
        schemeMapper.deleteById(id);
    }

    @Override
    public RoleSchemeResolution resolveForRole(Long roleId) {
        List<RoleDataScopeSchemeEntity> all = allSchemes();
        // 只有「一张方案都没有」才是未迁移部署，才退回历史口径；
        // 有方案但全被停用时必须失败收紧，不能因为停用就让所有端重新参与全部维度。
        if (all.isEmpty()) {
            return RoleSchemeResolution.legacy();
        }
        List<RoleDataScopeSchemeEntity> active = activeOnly(all);
        RoleEntity role = roleId == null ? null : roleMapper.selectById(roleId);
        RoleDataScopeSchemeEntity explicit = role == null ? null : findActiveByCode(role.getDataScopeScheme(), active);
        if (explicit != null) {
            return resolution(explicit, false);
        }
        RoleDataScopeSchemeEntity fallback = defaultScheme(active, inferRolePortal(roleId));
        if (fallback == null) {
            return new RoleSchemeResolution(null, "无可用方案",
                "未找到该端的默认方案，本角色不参与任何数据范围维度。", true, List.of(), false);
        }
        return resolution(fallback, true);
    }

    @Override
    public RoleSchemeResolution describe(String schemeCode, Long roleId) {
        if (schemeCode == null) {
            return resolveForRole(roleId);
        }
        if (schemeCode.isBlank() || DEFAULT_PREVIEW_CODE.equalsIgnoreCase(schemeCode.trim())) {
            // 显式要求「跟随端默认」预览：忽略角色当前挂载，直接按所属端的默认方案返回，
            // 这样授权弹窗把方案切回「跟随端默认」时能立刻看到该端实际生效的维度。
            List<RoleDataScopeSchemeEntity> all = allSchemes();
            if (all.isEmpty()) {
                return RoleSchemeResolution.legacy();
            }
            RoleDataScopeSchemeEntity fallback =
                defaultScheme(activeOnly(all), inferRolePortal(roleId));
            if (fallback == null) {
                return new RoleSchemeResolution(null, "跟随端默认",
                    "该端没有默认方案，本角色不参与任何数据范围维度。", true, List.of(), false);
            }
            return resolution(fallback, true);
        }
        RoleDataScopeSchemeEntity scheme = findActiveByCode(normalizeCode(schemeCode));
        if (scheme == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "数据范围方案不存在或已停用：" + schemeCode);
        }
        return resolution(scheme, false);
    }

    @Override
    public RoleSchemeAssignment resolveForRoles(Collection<Long> roleIds, String portal) {
        List<RoleDataScopeSchemeEntity> all = allSchemes();
        if (all.isEmpty()) {
            // 历史/未迁移部署：保持升级前口径，全部角色参与全部已注册维度
            return RoleSchemeAssignment.legacy();
        }
        List<RoleDataScopeSchemeEntity> active = activeOnly(all);
        if (roleIds == null || roleIds.isEmpty()) {
            return new RoleSchemeAssignment(false, Map.of());
        }
        List<Long> distinct = roleIds.stream().filter(Objects::nonNull).distinct().toList();
        if (distinct.isEmpty()) {
            return new RoleSchemeAssignment(false, Map.of());
        }
        RoleDataScopeSchemeEntity fallback = defaultScheme(active, normalizePortal(portal));
        Map<Long, Set<String>> keysByRole = new LinkedHashMap<>();
        for (RoleEntity role : roleMapper.selectBatchIds(distinct)) {
            RoleDataScopeSchemeEntity explicit = findActiveByCode(role.getDataScopeScheme(), active);
            RoleDataScopeSchemeEntity scheme = explicit == null ? fallback : explicit;
            keysByRole.put(role.getId(), scheme == null ? Set.of() : Set.copyOf(dimensionKeys(scheme.getId())));
        }
        return new RoleSchemeAssignment(false, Map.copyOf(keysByRole));
    }

    @Override
    public boolean existsActive(String schemeCode) {
        return findActiveByCode(schemeCode) != null;
    }

    // ---- 内部辅助 ----

    private List<RoleDataScopeSchemeEntity> allSchemes() {
        return schemeMapper.selectList(new LambdaQueryWrapper<RoleDataScopeSchemeEntity>()
            .orderByAsc(RoleDataScopeSchemeEntity::getSortOrder)
            .orderByAsc(RoleDataScopeSchemeEntity::getSchemeCode));
    }

    private List<RoleDataScopeSchemeEntity> activeSchemes() {
        return activeOnly(allSchemes());
    }

    private static List<RoleDataScopeSchemeEntity> activeOnly(List<RoleDataScopeSchemeEntity> schemes) {
        return schemes.stream().filter(RoleDataScopeSchemeServiceImpl::isActive).toList();
    }

    private static boolean isActive(RoleDataScopeSchemeEntity scheme) {
        return ACTIVE.equalsIgnoreCase(scheme.getStatus());
    }

    private List<String> dimensionKeys(Long schemeId) {
        if (schemeId == null) {
            return List.of();
        }
        return schemeDimMapper.selectList(new LambdaQueryWrapper<RoleDataScopeSchemeDimEntity>()
                .eq(RoleDataScopeSchemeDimEntity::getSchemeId, schemeId)
                .orderByAsc(RoleDataScopeSchemeDimEntity::getSortOrder)
                .orderByAsc(RoleDataScopeSchemeDimEntity::getDimensionKey))
            .stream()
            .map(RoleDataScopeSchemeDimEntity::getDimensionKey)
            .toList();
    }

    private RoleDataScopeSchemeEntity defaultScheme(List<RoleDataScopeSchemeEntity> all, String portal) {
        if (portal != null && !portal.isBlank()) {
            for (RoleDataScopeSchemeEntity scheme : all) {
                if (Boolean.TRUE.equals(scheme.getIsDefault()) && portal.equalsIgnoreCase(scheme.getAppliesPortal())) {
                    return scheme;
                }
            }
        }
        for (RoleDataScopeSchemeEntity scheme : all) {
            if (Boolean.TRUE.equals(scheme.getIsDefault())
                && (scheme.getAppliesPortal() == null || scheme.getAppliesPortal().isBlank())) {
                return scheme;
            }
        }
        return null;
    }

    private RoleSchemeResolution resolution(RoleDataScopeSchemeEntity scheme, boolean inherited) {
        return new RoleSchemeResolution(
            scheme.getSchemeCode(),
            scheme.getSchemeName(),
            scheme.getSchemeHint(),
            inherited,
            dimensionKeys(scheme.getId()),
            false);
    }

    /**
     * 角色所属端：业务角色往往同时授权了业务页面与某个业务端的入口菜单
     * （例如家长端角色也挂着「学员档案」这类管理后台页面），所以先看非管理后台端：
     * 恰好只有一个业务端时以它为准；没有或同时有多个业务端时按管理后台处理。
     * 显式挂方案的角色不会走到这里。
     */
    private String inferRolePortal(Long roleId) {
        if (roleId == null) {
            return PORTAL_ADMIN;
        }
        List<Long> menuIds = roleMenuMapper.selectList(new LambdaQueryWrapper<SystemRoleMenuEntity>()
                .eq(SystemRoleMenuEntity::getRoleId, roleId))
            .stream()
            .map(SystemRoleMenuEntity::getMenuId)
            .distinct()
            .toList();
        if (menuIds.isEmpty()) {
            return PORTAL_ADMIN;
        }
        Set<String> businessPortals = new LinkedHashSet<>();
        for (SystemMenuEntity menu : menuMapper.selectBatchIds(menuIds)) {
            if (menu == null || menu.getPortal() == null || menu.getPortal().isBlank()) {
                continue;
            }
            if (!PORTAL_ADMIN.equalsIgnoreCase(menu.getPortal())) {
                businessPortals.add(menu.getPortal().toLowerCase(Locale.ROOT));
            }
        }
        return businessPortals.size() == 1 ? businessPortals.iterator().next() : PORTAL_ADMIN;
    }

    private RoleDataScopeSchemeEntity findActiveByCode(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        return findActiveByCode(code, activeSchemes());
    }

    private RoleDataScopeSchemeEntity findActiveByCode(String code, List<RoleDataScopeSchemeEntity> all) {
        if (code == null || code.isBlank()) {
            return null;
        }
        return all.stream()
            .filter(scheme -> code.equalsIgnoreCase(scheme.getSchemeCode()))
            .findFirst()
            .orElse(null);
    }

    private RoleDataScopeSchemeEntity requireScheme(Long id) {
        RoleDataScopeSchemeEntity entity = id == null ? null : schemeMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "数据范围方案不存在：" + id);
        }
        return entity;
    }

    private List<String> validateDimensionKeys(Collection<String> requested) {
        Set<String> registered = dimensions.stream()
            .map(RoleDataScopeDimension::dimensionKey)
            .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
        List<String> keys = new ArrayList<>();
        if (requested != null) {
            for (String key : requested) {
                if (key == null || key.isBlank()) {
                    continue;
                }
                String normalized = key.trim().toUpperCase(Locale.ROOT);
                if (!registered.contains(normalized)) {
                    throw new BusinessException(ResultCode.BAD_REQUEST, "未注册的数据范围维度：" + key);
                }
                if (!keys.contains(normalized)) {
                    keys.add(normalized);
                }
            }
        }
        return keys;
    }

    private void replaceDimensions(Long schemeId, List<String> keys) {
        schemeDimMapper.physicalDeleteBySchemeId(schemeId);
        int sort = 10;
        for (String key : keys) {
            RoleDataScopeSchemeDimEntity entity = new RoleDataScopeSchemeDimEntity();
            entity.setSchemeId(schemeId);
            entity.setDimensionKey(key);
            entity.setSortOrder(sort);
            entity.setDeleted(Boolean.FALSE);
            schemeDimMapper.insert(entity);
            sort += 10;
        }
    }

    private void assertDefaultUnique(String portal, Long excludeId) {
        LambdaQueryWrapper<RoleDataScopeSchemeEntity> wrapper =
            new LambdaQueryWrapper<RoleDataScopeSchemeEntity>()
                .eq(RoleDataScopeSchemeEntity::getStatus, ACTIVE)
                .eq(RoleDataScopeSchemeEntity::getIsDefault, Boolean.TRUE);
        if (portal == null || portal.isBlank()) {
            wrapper.and(w -> w.isNull(RoleDataScopeSchemeEntity::getAppliesPortal)
                .or().eq(RoleDataScopeSchemeEntity::getAppliesPortal, ""));
        } else {
            wrapper.eq(RoleDataScopeSchemeEntity::getAppliesPortal, portal);
        }
        if (excludeId != null) {
            wrapper.ne(RoleDataScopeSchemeEntity::getId, excludeId);
        }
        Long count = schemeMapper.selectCount(wrapper);
        if (count != null && count > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "该端已存在默认方案，请先取消另一个方案的默认标记");
        }
    }

    private void requirePlatformAdmin() {
        AuthenticatedUser user = AuthContext.requireUser();
        if (user.roles() == null || !user.roles().contains(PLATFORM_ADMIN_ROLE)) {
            throw new BusinessException(ResultCode.FORBIDDEN, "只有平台管理员可以维护数据范围方案");
        }
    }

    private RoleDataScopeSchemeView toView(RoleDataScopeSchemeEntity entity, List<String> keys) {
        return new RoleDataScopeSchemeView(
            entity.getId(),
            entity.getSchemeCode(),
            entity.getSchemeName(),
            entity.getAppliesPortal(),
            entity.getSchemeHint(),
            entity.getIsDefault(),
            entity.getIsSystem(),
            entity.getStatus(),
            entity.getSortOrder(),
            keys);
    }

    private String normalizeCode(String code) {
        return requireText(code, "方案编码不能为空").toUpperCase(Locale.ROOT);
    }

    private String normalizePortal(String portal) {
        String normalized = normalizeNullable(portal);
        return normalized == null ? null : normalized.toLowerCase(Locale.ROOT);
    }

    private String normalizeNullable(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String defaultStatus(String status) {
        String normalized = normalizeNullable(status);
        return normalized == null ? ACTIVE : normalized;
    }

    private String requireText(String value, String message) {
        String normalized = normalizeNullable(value);
        if (normalized == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, message);
        }
        return normalized;
    }
}
