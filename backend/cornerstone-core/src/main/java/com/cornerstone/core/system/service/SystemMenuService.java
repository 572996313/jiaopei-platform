package com.cornerstone.core.system.service;

import com.cornerstone.core.system.dto.MenuCreateRequest;
import com.cornerstone.core.system.dto.MenuUpdateRequest;
import com.cornerstone.core.system.dto.MenuView;
import com.cornerstone.core.system.dto.RoleAuthorizationView;
import com.cornerstone.core.system.dto.RoleDataScopeSaveRequest;
import com.cornerstone.core.system.dto.RoleMenuUpdateRequest;
import java.util.List;
import java.util.Set;

public interface SystemMenuService {

    List<MenuView> tree();

    List<MenuView> listMenus();

    /**
     * 列表配置页的菜单目录：仅后台端(portal=admin)的目录与页面节点，不含按钮。
     * 与 {@link #tree()} 不同，它由列表配置权限读取，供「按菜单归类列表配置」使用。
     */
    List<MenuView> listConfigMenuOptions();

    MenuView createMenu(MenuCreateRequest request);

    MenuView updateMenu(Long id, MenuUpdateRequest request);

    void deleteMenu(Long id);

    List<Long> getRoleMenuIds(Long roleId);

    List<Long> updateRoleMenus(Long roleId, RoleMenuUpdateRequest request);

    /**
     * 角色授权界面读取：已勾选的页面/操作节点 + 历史预设权限码 + 当前机构的数据范围。
     */
    RoleAuthorizationView getRoleAuthorization(Long roleId, Long institutionId);

    /**
     * 同上；{@code schemeCode} 非空时按该数据范围方案预览维度（授权弹窗切换方案时立即刷新）。
     */
    default RoleAuthorizationView getRoleAuthorization(Long roleId, Long institutionId, String schemeCode) {
        return getRoleAuthorization(roleId, institutionId);
    }

    /**
     * 角色授权界面保存：只接受按钮授权目录内的页面与操作节点，自动补齐目录祖先，
     * 并保留目录之外的既有权（如小程序端节点），避免界面看不到的授权被静默删除。
     * 数据范围与菜单授权在同一事务内保存；仅当页面/按钮授权真的变化时才失效该角色的在线会话，
     * 只调整数据范围不踢人（范围在查询侧按库实时收窄）。
     */
    RoleAuthorizationView updateRoleAuthorization(Long roleId, RoleMenuUpdateRequest request,
                                                 Long institutionId);

    /**
     * 只保存数据范围（方案 + 各维度），不触碰页面/按钮授权。
     * 数据范围在查询侧按库实时收窄，因此不失效在线会话。
     */
    RoleAuthorizationView updateRoleDataScope(Long roleId, RoleDataScopeSaveRequest request,
                                              Long institutionId);

    Set<String> getPermissionCodesByRoleIds(List<Long> roleIds);

    List<MenuView> currentUserMenus();
}
