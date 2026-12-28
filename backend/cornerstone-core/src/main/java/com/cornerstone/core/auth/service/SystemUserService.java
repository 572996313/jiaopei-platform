package com.cornerstone.core.auth.service;

import com.cornerstone.core.auth.dto.ResetPasswordResponse;
import com.cornerstone.core.auth.dto.UserCreateRequest;
import com.cornerstone.core.auth.dto.UserPageQuery;
import com.cornerstone.core.auth.dto.UserRoleUpdateRequest;
import com.cornerstone.core.auth.dto.UserStatusUpdateRequest;
import com.cornerstone.core.auth.dto.UserScopeTreeNode;
import com.cornerstone.core.auth.dto.UserUpdateRequest;
import com.cornerstone.core.auth.dto.UserView;
import com.cornerstone.core.common.api.PageResult;
import java.util.List;

public interface SystemUserService {

    List<UserView> listUsers();

    /**
     * 用户管理左树的完整数据：机构树 + 各机构部门子树 + 「未分配部门」虚拟节点，
     * 一次请求合成平铺行（前端按 id/parentId 组树）。
     *
     * <p>可见范围与组织架构页同口径：平台管理员全量，其他账号只看自己所在机构节点
     * 及其子树（org_path 前缀）。机构与部门两套 ID 空间的复合键见
     * {@link UserScopeTreeNode}。</p>
     */
    List<UserScopeTreeNode> scopeTree();

    PageResult<UserView> pageUsers(UserPageQuery query);

    UserView createUser(UserCreateRequest request);

    UserView updateUser(Long id, UserUpdateRequest request);

    /**
     * 只切换账号启用/停用状态：不重写资料字段，停用同时让该账号的会话失效。
     * 与全量更新接口共用「启用→停用踢会话」的口径，供列表页启停按钮直调。
     */
    UserView updateUserStatus(Long id, UserStatusUpdateRequest request);

    ResetPasswordResponse resetPassword(Long id);

    UserView updateRoles(Long id, UserRoleUpdateRequest request);

    /**
     * 注销账号：物理删除账号行及其角色关联、注册凭证，业务域档案的归属由
     * {@link com.cornerstone.core.auth.event.UserAccountDeregisteredEvent} 的监听器清理。
     *
     * <p>必须是已停用的账号才能注销，且不能注销自己或最后一个可用的平台管理员。</p>
     */
    void deregisterUser(Long id);
}
