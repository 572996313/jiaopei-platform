package com.cornerstone.core.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cornerstone.core.auth.context.AuthContext;
import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.auth.domain.RoleEntity;
import com.cornerstone.core.auth.mapper.RoleMapper;
import com.cornerstone.core.auth.scope.RoleSchemeResolution;
import com.cornerstone.core.auth.service.AuthApplicationService;
import com.cornerstone.core.common.api.PageResult;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.status.CommonStatus;
import com.cornerstone.core.system.domain.SystemMenuEntity;
import com.cornerstone.core.system.domain.SystemRoleMenuEntity;
import com.cornerstone.core.system.dto.MenuCreateRequest;
import com.cornerstone.core.system.dto.MenuPageQuery;
import com.cornerstone.core.system.dto.MenuUpdateRequest;
import com.cornerstone.core.system.dto.MenuView;
import com.cornerstone.core.system.dto.RoleAuthorizationView;
import com.cornerstone.core.system.dto.RoleDataScopeSaveRequest;
import com.cornerstone.core.system.dto.RoleMenuUpdateRequest;
import com.cornerstone.core.system.feature.FeatureGrantService;
import com.cornerstone.core.system.mapper.SystemMenuMapper;
import com.cornerstone.core.system.mapper.SystemRoleMenuMapper;
import com.cornerstone.core.system.service.RoleDataScopeService;
import com.cornerstone.core.system.service.SystemMenuService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SystemMenuServiceImpl implements SystemMenuService {

    private static final String PLATFORM_ADMIN_ROLE = "PLATFORM_ADMIN";
    private static final String PLATFORM_ROOT_MENU_CODE = "system";
    private static final String PORTAL_ADMIN = "admin";
    private static final String TYPE_CATALOG = "catalog";
    private static final String TYPE_MENU = "menu";
    private static final String TYPE_BUTTON = "button";

    /** 前端组件参数(props_json)最大长度,与 sys_menu.props_json 列宽、请求 DTO 保持一致 */
    private static final int PROPS_JSON_MAX_LENGTH = 1000;

    private final SystemMenuMapper menuMapper;
    private final SystemRoleMenuMapper roleMenuMapper;
    private final RoleMapper roleMapper;
    private final RoleDataScopeService roleDataScopeService;
    /** 页面功能授权：与菜单节点授权同事务保存，登录快照按功能集合生成 */
    private final FeatureGrantService featureGrantService;
    /**
     * 会话失效入口。用 ObjectProvider 延迟解析而不是直接构造注入：
     * AuthApplicationServiceImpl → UserAccessTokenService → SystemMenuService 已经成环，
     * 这里再直接注回 AuthApplicationService 会让容器启动报 circular reference。
     */
    private final ObjectProvider<AuthApplicationService> authApplicationService;
    /** 校验 props_json 是合法 JSON 对象；具体键由前端组件注册表定义，后端不认识 */
    private final ObjectMapper objectMapper;

    public SystemMenuServiceImpl(SystemMenuMapper menuMapper, SystemRoleMenuMapper roleMenuMapper,
                                 RoleMapper roleMapper,
                                 RoleDataScopeService roleDataScopeService,
                                 FeatureGrantService featureGrantService,
                                 ObjectProvider<AuthApplicationService> authApplicationService,
                                 ObjectMapper objectMapper) {
        this.menuMapper = menuMapper;
        this.roleMenuMapper = roleMenuMapper;
        this.roleMapper = roleMapper;
        this.roleDataScopeService = roleDataScopeService;
        this.featureGrantService = featureGrantService;
        this.authApplicationService = authApplicationService;
        this.objectMapper = objectMapper;
    }

    @Override
    public List<MenuView> tree() {
        return buildTree(listMenuEntities());
    }

    @Override
    public List<MenuView> listMenus() {
        return listMenuEntities().stream()
            .map(menu -> toView(menu, List.of()))
            .toList();
    }

    @Override
    public PageResult<MenuView> pageMenus(MenuPageQuery query) {
        LambdaQueryWrapper<SystemMenuEntity> wrapper = new LambdaQueryWrapper<>();
        Long scopeId = query.getMenuId();
        if (scopeId != null) {
            Set<Long> scopeIds = collectSubtreeIds(listMenuEntities(), scopeId);
            if (scopeIds.isEmpty()) {
                // 选中节点已不存在（菜单被删）：没有可匹配的节点，直接空页
                return new PageResult<>(List.of(), 0, query.getPage(), query.getPageSize());
            }
            wrapper.in(SystemMenuEntity::getId, scopeIds);
        }
        // 目录排在前、页面排在后（menu_type 字典序 catalog < menu 天然满足），
        // 组内再按排序号、菜单编码升序，与树内同级顺序（menuComparator）保持一致
        wrapper.orderByAsc(SystemMenuEntity::getMenuType)
            .orderByAsc(SystemMenuEntity::getSortNo)
            .orderByAsc(SystemMenuEntity::getMenuCode);
        Page<SystemMenuEntity> page = menuMapper.selectPage(query.toPage(), wrapper);
        return PageResult.of(page, menu -> toView(menu, List.of()));
    }

    /** 选中节点 id → 它自己及其全部后代节点 id；节点不存在返回空集 */
    private Set<Long> collectSubtreeIds(List<SystemMenuEntity> menus, Long rootId) {
        boolean rootExists = menus.stream().anyMatch(menu -> rootId.equals(menu.getId()));
        if (!rootExists) {
            return Set.of();
        }
        Map<Long, List<SystemMenuEntity>> childrenByParent = new LinkedHashMap<>();
        for (SystemMenuEntity menu : menus) {
            if (menu.getParentId() != null) {
                childrenByParent.computeIfAbsent(menu.getParentId(), key -> new ArrayList<>())
                    .add(menu);
            }
        }
        Set<Long> ids = new LinkedHashSet<>();
        Deque<Long> queue = new ArrayDeque<>();
        queue.add(rootId);
        while (!queue.isEmpty()) {
            Long id = queue.poll();
            if (!ids.add(id)) {
                continue;
            }
            for (SystemMenuEntity child : childrenByParent.getOrDefault(id, List.of())) {
                queue.add(child.getId());
            }
        }
        return ids;
    }

    @Override
    public List<MenuView> listConfigMenuOptions() {
        // 按端隔离:学生端/家长端的页面不承载后台列表,不进列表配置的归类树
        List<SystemMenuEntity> menus = listMenuEntities().stream()
            .filter(menu -> PORTAL_ADMIN.equals(menu.getPortal()))
            .filter(menu -> TYPE_CATALOG.equals(menu.getMenuType()) || TYPE_MENU.equals(menu.getMenuType()))
            .toList();
        return buildTree(menus);
    }

    @Override
    @Transactional
    public MenuView createMenu(MenuCreateRequest request) {
        validateParent(request.parentId(), null);
        SystemMenuEntity entity = new SystemMenuEntity();
        entity.setParentId(request.parentId());
        entity.setMenuCode(normalize(request.menuCode()));
        entity.setMenuName(normalize(request.menuName()));
        entity.setMenuType(normalize(request.menuType()));
        rejectButtonType(entity.getMenuType());
        entity.setPath(normalize(request.path()));
        entity.setComponent(normalize(request.component()));
        entity.setPropsJson(normalizePropsJson(request.propsJson()));
        entity.setPermissionCode(normalize(request.permissionCode()));
        entity.setIcon(normalize(request.icon()));
        entity.setSortNo(request.sortNo() == null ? 0 : request.sortNo());
        entity.setVisible(request.visible() == null ? Boolean.TRUE : request.visible());
        entity.setStatus(CommonStatus.requireValidOrDefault("菜单状态", request.status()));
        entity.setRemark(request.remark());
        entity.setDeleted(Boolean.FALSE);
        validateMenuPath(entity.getPath());
        assertUniqueMenuPath(PORTAL_ADMIN, entity.getMenuType(), entity.getPath(), null);
        validatePropsJson(entity.getPropsJson());
        try {
            menuMapper.insert(entity);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "菜单编码已存在：" + entity.getMenuCode());
        }
        return toView(entity, List.of());
    }

    @Override
    @Transactional
    public MenuView updateMenu(Long id, MenuUpdateRequest request) {
        SystemMenuEntity entity = requireMenu(id);
        validateParent(request.parentId(), id);
        String previousPermissionCode = entity.getPermissionCode();
        String previousStatus = entity.getStatus();
        entity.setParentId(request.parentId());
        entity.setMenuName(normalize(request.menuName()));
        entity.setMenuType(normalize(request.menuType()));
        rejectButtonType(entity.getMenuType());
        entity.setPath(normalize(request.path()));
        entity.setComponent(normalize(request.component()));
        entity.setPropsJson(normalizePropsJson(request.propsJson()));
        // 权限码已冻结：界面不再提供编辑入口。请求不传（null）时保留旧值，
        // 避免菜单管理保存其他字段时把历史权限码静默清空。
        entity.setPermissionCode(request.permissionCode() == null
            ? previousPermissionCode
            : normalize(request.permissionCode()));
        entity.setIcon(normalize(request.icon()));
        entity.setSortNo(request.sortNo() == null ? 0 : request.sortNo());
        entity.setVisible(request.visible() == null ? Boolean.TRUE : request.visible());
        entity.setStatus(CommonStatus.requireValidIfPresent("菜单状态", request.status()));
        entity.setRemark(request.remark());
        validateMenuPath(entity.getPath());
        String portal = entity.getPortal() == null ? PORTAL_ADMIN : entity.getPortal();
        assertUniqueMenuPath(portal, entity.getMenuType(), entity.getPath(), id);
        validatePropsJson(entity.getPropsJson());
        menuMapper.updateById(entity);
        // 改权限码或停用节点会改变持有者的权限快照；底座此前没覆盖这条路径，
        // 不踢会话会让旧权限在令牌过期前继续可用（AGENTS「安全与数据一致性约定」第 2 条）。
        if (!java.util.Objects.equals(previousPermissionCode, entity.getPermissionCode())
            || !java.util.Objects.equals(previousStatus, entity.getStatus())) {
            invalidateRolesHoldingMenu(id);
        }
        return toView(entity, List.of());
    }

    @Override
    @Transactional
    public void deleteMenu(Long id) {
        requireMenu(id);
        Long childCount = menuMapper.selectCount(new LambdaQueryWrapper<SystemMenuEntity>()
            .eq(SystemMenuEntity::getParentId, id));
        if (childCount != null && childCount > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "菜单存在子节点，不能删除");
        }
        invalidateRolesHoldingMenu(id);
        menuMapper.physicalDeleteById(id);
    }

    @Override
    public List<Long> getRoleMenuIds(Long roleId) {
        requireRole(roleId);
        return roleMenuMapper.selectList(new LambdaQueryWrapper<SystemRoleMenuEntity>()
                .eq(SystemRoleMenuEntity::getRoleId, roleId))
            .stream()
            .map(SystemRoleMenuEntity::getMenuId)
            .toList();
    }

    @Override
    @Transactional
    public List<Long> updateRoleMenus(Long roleId, RoleMenuUpdateRequest request) {
        assertCanModifyRole(requireRole(roleId));
        Set<Long> menuIds = new LinkedHashSet<>(request.menuIds() == null ? List.of() : request.menuIds());
        validateMenus(menuIds);
        roleMenuMapper.physicalDeleteByRoleId(roleId);
        for (Long menuId : menuIds) {
            SystemRoleMenuEntity relation = new SystemRoleMenuEntity();
            relation.setRoleId(roleId);
            relation.setMenuId(menuId);
            relation.setDeleted(Boolean.FALSE);
            roleMenuMapper.insert(relation);
        }
        // 菜单授权决定权限快照，改完必须踢掉该角色的在线会话，否则收回的权限在令牌过期前仍然可用
        authApplicationService.getObject().invalidateUserSessionsByRole(roleId);
        return new ArrayList<>(menuIds);
    }

    @Override
    public RoleAuthorizationView getRoleAuthorization(Long roleId, Long institutionId) {
        return getRoleAuthorization(roleId, institutionId, null);
    }

    @Override
    public RoleAuthorizationView getRoleAuthorization(Long roleId, Long institutionId, String schemeCode) {
        RoleEntity role = requireRole(roleId);
        RoleSchemeResolution scheme = schemeOrLegacy(roleDataScopeService.describeScheme(roleId, schemeCode));
        return new RoleAuthorizationView(roleId, getRoleMenuIds(roleId),
            roleDataScopeService.list(roleId, institutionId, schemeCode),
            role.getDataScopeScheme(),
            scheme.schemeLabel(),
            scheme.schemeHint(),
            scheme.inherited(),
            featureGrantService.roleFeatureIds(roleId));
    }

    @Override
    @Transactional
    public RoleAuthorizationView updateRoleAuthorization(Long roleId, RoleMenuUpdateRequest request,
                                                        Long institutionId) {
        RoleEntity role = requireRole(roleId);
        assertCanModifyRole(role);
        Set<Long> requested = new LinkedHashSet<>(request.menuIds() == null ? List.of() : request.menuIds());

        Map<Long, SystemMenuEntity> menuById = menuMapper.selectList(new LambdaQueryWrapper<SystemMenuEntity>())
            .stream()
            .collect(Collectors.toMap(SystemMenuEntity::getId, Function.identity(), (left, right) -> left));
        Set<Long> pageIds = menuById.values().stream()
            .filter(menu -> PORTAL_ADMIN.equals(menu.getPortal()) && TYPE_MENU.equals(menu.getMenuType()))
            .map(SystemMenuEntity::getId)
            .collect(Collectors.toSet());

        // 可授权目录 = 管理端页面节点。button 节点已退役（2026-12），角色授权只保存页面 + 页面功能，
        // 不再接受按钮节点 id；历史遗留的按钮授权由启动清理任务移除。
        Set<Long> managed = pageIds;

        Set<Long> outsideCatalog = new LinkedHashSet<>(requested);
        outsideCatalog.removeAll(managed);
        if (!outsideCatalog.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "授权项不在可授权目录内，请刷新页面后重试");
        }

        // 功能授权可选；null=旧版前端未提交，保持原功能授权不动。
        Set<Long> requestedFeatureIds = request.featureIds() == null
            ? null
            : new LinkedHashSet<>(request.featureIds());
        if (requestedFeatureIds != null && !requestedFeatureIds.isEmpty()) {
            Map<Long, Long> pageIdByFeature =
                featureGrantService.pageIdByFeatureId(requestedFeatureIds);
            if (pageIdByFeature.size() != requestedFeatureIds.size()) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "部分功能不存在，请刷新页面后重试");
            }
            Set<Long> requestedPageIds = requested.stream()
                .filter(pageIds::contains)
                .collect(Collectors.toCollection(LinkedHashSet::new));
            for (Map.Entry<Long, Long> entry : pageIdByFeature.entrySet()) {
                if (!requestedPageIds.contains(entry.getValue())) {
                    throw new BusinessException(ResultCode.BAD_REQUEST,
                        "功能所属页面未勾选，请刷新页面后重试");
                }
            }
        }
        Set<Long> existingFeatureIds = new LinkedHashSet<>(featureGrantService.roleFeatureIds(roleId));

        // 只有页面节点需要补祖先目录；button 退役后请求里只剩页面 id。
        Set<Long> touchedPageIds = new LinkedHashSet<>();
        for (Long menuId : requested) {
            if (pageIds.contains(menuId)) {
                touchedPageIds.add(menuId);
            }
        }

        // 目录之外的既有权（如小程序端节点）界面看不到，保存时原样保留，避免静默收权。
        Set<Long> existingMenuIds = new LinkedHashSet<>(getRoleMenuIds(roleId));
        Set<Long> finalMenuIds = new LinkedHashSet<>();
        for (Long menuId : existingMenuIds) {
            if (!managed.contains(menuId)) {
                finalMenuIds.add(menuId);
            }
        }

        // 只拦"新增"系统设置子树的页面：历史授权原样保存或撤销都不该被 403 挡住，
        // 否则非平台管理员连改一下角色名称都会失败。
        Set<Long> addedPageIds = new LinkedHashSet<>(touchedPageIds);
        addedPageIds.removeAll(existingMenuIds);
        requirePlatformSubtreePermission(addedPageIds, menuById);

        Set<Long> desired = new LinkedHashSet<>(requested);
        for (Long pageId : touchedPageIds) {
            addAncestors(pageId, menuById, desired);
        }
        finalMenuIds.addAll(desired);

        roleMenuMapper.physicalDeleteByRoleId(roleId);
        for (Long menuId : finalMenuIds) {
            SystemRoleMenuEntity relation = new SystemRoleMenuEntity();
            relation.setRoleId(roleId);
            relation.setMenuId(menuId);
            relation.setDeleted(Boolean.FALSE);
            roleMenuMapper.insert(relation);
        }
        // 先落方案再保存维度：replace 按角色当前生效方案校验，方案外的维度会被拒绝。
        // null 表示旧前端未提交方案选择，保持原方案不动；空串表示清空，跟随端默认方案。
        if (request.dataScopeScheme() != null) {
            roleDataScopeService.updateRoleScheme(roleId, request.dataScopeScheme());
        }
        // 数据范围与页面/按钮授权同事务保存；null 表示旧前端未提交这一块，保持原范围不动
        roleDataScopeService.replace(roleId, institutionId, request.dataScopes());
        Set<Long> finalFeatureIds = new LinkedHashSet<>(existingFeatureIds);
        if (requestedFeatureIds != null) {
            featureGrantService.replaceRoleFeatures(roleId, requestedFeatureIds);
            finalFeatureIds = requestedFeatureIds;
        }
        // 只有页面/按钮/功能授权真的变了才踢会话：权限快照写在令牌里，范围变化由查询侧按库实时收窄，
        // 不必强制重新登录。仅调整数据范围却把整批用户踢下线，是很突兀的副作用。
        if (!finalMenuIds.equals(existingMenuIds) || !finalFeatureIds.equals(existingFeatureIds)) {
            authApplicationService.getObject().invalidateUserSessionsByRole(roleId);
        }
        // 方案可能刚被改过，重新读取角色以返回最新的方案挂载值
        RoleEntity updated = requireRole(roleId);
        RoleSchemeResolution scheme = schemeOrLegacy(roleDataScopeService.describeScheme(roleId, null));
        return new RoleAuthorizationView(roleId, new ArrayList<>(finalMenuIds),
            roleDataScopeService.list(roleId, institutionId),
            updated.getDataScopeScheme(),
            scheme.schemeLabel(),
            scheme.schemeHint(),
            scheme.inherited(),
            new ArrayList<>(finalFeatureIds));
    }

    @Override
    @Transactional
    public RoleAuthorizationView updateRoleDataScope(Long roleId, RoleDataScopeSaveRequest request,
                                                     Long institutionId) {
        assertCanModifyRole(requireRole(roleId));
        // 先落方案再保存维度：replace 按角色当前生效方案校验，方案外的维度会被拒绝。
        if (request.dataScopeScheme() != null) {
            roleDataScopeService.updateRoleScheme(roleId, request.dataScopeScheme());
        }
        roleDataScopeService.replace(roleId, institutionId, request.dataScopes());
        // 数据范围在查询侧按库实时收窄，不失效在线会话。
        return getRoleAuthorization(roleId, institutionId);
    }

    @Override
    public List<MenuView> currentUserMenus() {
        AuthenticatedUser user = AuthContext.requireUser();
        if (user.roles().isEmpty()) {
            return List.of();
        }
        List<Long> roleIds = roleMapper.selectList(new LambdaQueryWrapper<RoleEntity>()
                .in(RoleEntity::getRoleCode, user.roles())
                .eq(RoleEntity::getStatus, CommonStatus.ACTIVE))
            .stream()
            .map(RoleEntity::getId)
            .toList();
        if (roleIds.isEmpty()) {
            return List.of();
        }
        List<Long> menuIds = roleMenuMapper.selectList(new LambdaQueryWrapper<SystemRoleMenuEntity>()
                .in(SystemRoleMenuEntity::getRoleId, roleIds))
            .stream()
            .map(SystemRoleMenuEntity::getMenuId)
            .distinct()
            .toList();
        if (menuIds.isEmpty()) {
            return List.of();
        }
        // 端隔离:只返回当前用户所属端(portal)的功能清单。旧令牌无 portal 时兜底按 admin 过滤,保证后台行为不变
        String portal = user.portal() == null ? "admin" : user.portal();
        List<SystemMenuEntity> menus = menuMapper.selectList(new LambdaQueryWrapper<SystemMenuEntity>()
                .in(SystemMenuEntity::getId, menuIds)
                .eq(SystemMenuEntity::getStatus, CommonStatus.ACTIVE)
                .eq(SystemMenuEntity::getVisible, Boolean.TRUE)
                .eq(SystemMenuEntity::getPortal, portal))
            .stream()
            // 页面入口只看角色是否被授予该页面；按钮/接口能做什么由页面功能授权决定，
            // 不再用页面节点上的旧权限码二次过滤，否则只读角色会被整页挡掉。
            .sorted(menuComparator())
            .toList();
        return buildTree(menus);
    }

    private List<SystemMenuEntity> listMenuEntities() {
        return menuMapper.selectList(new LambdaQueryWrapper<SystemMenuEntity>())
            .stream()
            .sorted(menuComparator())
            .toList();
    }

    private List<MenuView> buildTree(List<SystemMenuEntity> menus) {
        Map<Long, SystemMenuEntity> menuById = menus.stream()
            .collect(Collectors.toMap(SystemMenuEntity::getId, Function.identity(), (left, right) -> left));
        Map<Long, List<SystemMenuEntity>> childrenByParent = menus.stream()
            .filter(menu -> menu.getParentId() != null && menuById.containsKey(menu.getParentId()))
            .collect(Collectors.groupingBy(SystemMenuEntity::getParentId));
        return menus.stream()
            .filter(menu -> menu.getParentId() == null || !menuById.containsKey(menu.getParentId()))
            .map(menu -> toTreeView(menu, childrenByParent))
            .toList();
    }

    private MenuView toTreeView(SystemMenuEntity menu, Map<Long, List<SystemMenuEntity>> childrenByParent) {
        List<MenuView> children = childrenByParent.getOrDefault(menu.getId(), List.of()).stream()
            .sorted(menuComparator())
            .map(child -> toTreeView(child, childrenByParent))
            .toList();
        return toView(menu, children);
    }

    private MenuView toView(SystemMenuEntity entity, List<MenuView> children) {
        return new MenuView(
            entity.getId(),
            entity.getParentId(),
            entity.getMenuCode(),
            entity.getMenuName(),
            entity.getMenuType(),
            entity.getPath(),
            entity.getComponent(),
            entity.getPropsJson(),
            entity.getPermissionCode(),
            entity.getIcon(),
            entity.getSortNo(),
            entity.getVisible(),
            entity.getStatus(),
            entity.getRemark(),
            children
        );
    }

    /**
     * 2026-12 起菜单不再维护 button 节点：按钮只在列表配置（actions_json）里定义，
     * 授权粒度由页面功能承载。存量按钮已由启动清理任务删除，这里拦截新建或改回。
     */
    private void rejectButtonType(String menuType) {
        if (TYPE_BUTTON.equals(menuType)) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "菜单不再维护按钮节点：按钮请在列表配置里维护，权限请到页面功能里配置");
        }
    }

    private void validateParent(Long parentId, Long selfId) {
        if (parentId == null) {
            return;
        }
        if (parentId.equals(selfId)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "上级菜单不能选择自己");
        }
        SystemMenuEntity parent = requireMenu(parentId);
        // 菜单树只有「分组 → 页面」两层。按钮退役后，页面下再挂节点没有业务含义，
        // 而侧边栏只渲染两层，挂上去的孩子会变成找不到的孤儿。
        if (TYPE_MENU.equals(parent.getMenuType())) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "页面节点下不能再挂子节点：菜单只支持「分组 → 页面」两层");
        }
    }

    /**
     * 补祖先目录：`buildTree` 会把父节点未授权的子节点提升成根，
     * 只勾页面不勾目录的表现是"分组消失、入口散在顶层"。
     */
    private void addAncestors(Long menuId, Map<Long, SystemMenuEntity> menuById, Set<Long> target) {
        SystemMenuEntity current = menuById.get(menuId);
        Set<Long> visited = new LinkedHashSet<>();
        while (current != null && current.getParentId() != null && visited.add(current.getId())) {
            Long parentId = current.getParentId();
            target.add(parentId);
            current = menuById.get(parentId);
        }
    }

    /**
     * 非平台管理员不能给角色授予「系统设置」子树：底座用户/角色/机构三条链路尚未按机构范围校验，
     * 勾上即跨机构读写（AGENTS「安全与数据一致性约定」第 8 条）。
     */
    private void requirePlatformSubtreePermission(Set<Long> pageIds, Map<Long, SystemMenuEntity> menuById) {
        if (pageIds.isEmpty()) {
            return;
        }
        // 平台管理员角色放行；其余角色一律按「系统设置」子树拦下
        AuthenticatedUser user = AuthContext.currentUser().orElse(null);
        if (user != null && user.roles() != null && user.roles().contains(PLATFORM_ADMIN_ROLE)) {
            return;
        }
        for (Long pageId : pageIds) {
            SystemMenuEntity current = menuById.get(pageId);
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

    private void invalidateRolesHoldingMenu(Long menuId) {
        List<Long> roleIds = roleMenuMapper.selectList(new LambdaQueryWrapper<SystemRoleMenuEntity>()
                .eq(SystemRoleMenuEntity::getMenuId, menuId))
            .stream()
            .map(SystemRoleMenuEntity::getRoleId)
            .distinct()
            .toList();
        for (Long roleId : roleIds) {
            authApplicationService.getObject().invalidateUserSessionsByRole(roleId);
        }
    }

    private void validateMenus(Set<Long> menuIds) {
        if (menuIds.isEmpty()) {
            return;
        }
        List<SystemMenuEntity> menus = menuMapper.selectBatchIds(menuIds);
        if (menus.size() != menuIds.size()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "部分菜单不存在");
        }
    }

    private RoleEntity requireRole(Long roleId) {
        RoleEntity role = roleMapper.selectById(roleId);
        if (role == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "角色不存在：" + roleId);
        }
        return role;
    }

    /**
     * 非平台管理员不得改动平台管理员角色（否则可借授权/数据范围接管平台权限）。
     * 无登录上下文（单测直接构造）时不拦，运行时请求一定带认证主体。
     */
    private void assertCanModifyRole(RoleEntity role) {
        if (!PLATFORM_ADMIN_ROLE.equalsIgnoreCase(role.getRoleCode())) {
            return;
        }
        boolean isPlatformAdmin = AuthContext.currentUser()
            .map(user -> user.roles() != null && user.roles().contains(PLATFORM_ADMIN_ROLE))
            .orElse(true);
        if (!isPlatformAdmin) {
            throw new BusinessException(ResultCode.FORBIDDEN, "只有平台管理员可以修改平台管理员角色");
        }
    }

    /** 旧实现/测试桩没有方案概念时按历史口径（全部维度参与）兜底，避免授权弹窗直接 500。 */
    private RoleSchemeResolution schemeOrLegacy(RoleSchemeResolution scheme) {
        return scheme == null ? RoleSchemeResolution.legacy() : scheme;
    }

    private SystemMenuEntity requireMenu(Long id) {
        SystemMenuEntity entity = menuMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "菜单不存在：" + id);
        }
        return entity;
    }

    private Comparator<SystemMenuEntity> menuComparator() {
        return Comparator
            .comparing((SystemMenuEntity menu) -> menu.getSortNo() == null ? 0 : menu.getSortNo())
            .thenComparing(SystemMenuEntity::getMenuCode);
    }

    private String normalize(String value) {
        return value == null ? null : value.trim();
    }

    private String normalizePropsJson(String propsJson) {
        String normalized = normalize(propsJson);
        return normalized == null || normalized.isBlank() ? null : normalized;
    }

    /**
     * props_json 的键由前端组件注册表定义，后端只保证它是合法的 JSON 对象，
     * 避免前端解析时炸掉；不校验具体键，新增组件模板不需要改后端。
     */
    private void validatePropsJson(String propsJson) {
        if (propsJson == null) {
            return;
        }
        if (propsJson.length() > PROPS_JSON_MAX_LENGTH) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "组件参数长度不能超过" + PROPS_JSON_MAX_LENGTH + "个字符");
        }
        try {
            JsonNode node = objectMapper.readTree(propsJson);
            if (node == null || !node.isObject()) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "组件参数必须是 JSON 对象");
            }
        } catch (JsonProcessingException exception) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "组件参数必须是合法的 JSON 对象");
        }
    }

    /**
     * 页面路径会被前端兜底路由直接用于匹配菜单节点，必须是站内绝对路径；
     * 查询串、锚点、反斜杠、目录穿越都不属于页面地址，提前拦掉。
     */
    private void validateMenuPath(String path) {
        if (path == null) {
            return;
        }
        if (!path.startsWith("/")) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "页面路径必须以 / 开头：" + path);
        }
        if (path.contains("..") || path.contains("?") || path.contains("#") || path.contains("://")
            || path.contains("\\")) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "页面路径不能包含 ..、?、#、:// 或反斜杠：" + path);
        }
        if (path.chars().anyMatch(Character::isWhitespace)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "页面路径不能包含空格：" + path);
        }
    }

    /**
     * 同一端内的页面路径唯一：前端按路径匹配菜单节点，重路径会让后注册的页面永远进不去。
     */
    private void assertUniqueMenuPath(String portal, String menuType, String path, Long selfId) {
        if (!TYPE_MENU.equals(menuType) || path == null) {
            return;
        }
        LambdaQueryWrapper<SystemMenuEntity> wrapper = new LambdaQueryWrapper<SystemMenuEntity>()
            .eq(SystemMenuEntity::getPortal, portal)
            .eq(SystemMenuEntity::getMenuType, TYPE_MENU)
            .eq(SystemMenuEntity::getPath, path)
            .ne(selfId != null, SystemMenuEntity::getId, selfId);
        Long duplicated = menuMapper.selectCount(wrapper);
        if (duplicated != null && duplicated > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "页面路径已被其他菜单使用：" + path);
        }
    }
}
