package com.cornerstone.core.auth.controller;

import com.cornerstone.core.system.feature.FeatureApi;
import com.cornerstone.core.auth.dto.ResetPasswordResponse;
import com.cornerstone.core.auth.dto.UserCreateRequest;
import com.cornerstone.core.auth.dto.UserPageQuery;
import com.cornerstone.core.auth.dto.UserRoleUpdateRequest;
import com.cornerstone.core.auth.dto.UserScopeTreeNode;
import com.cornerstone.core.auth.dto.UserStatusUpdateRequest;
import com.cornerstone.core.auth.dto.UserUpdateRequest;
import com.cornerstone.core.auth.dto.UserView;
import com.cornerstone.core.auth.service.SystemUserService;
import com.cornerstone.core.common.api.ApiResponse;
import com.cornerstone.core.common.api.PageResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springdoc.core.annotations.ParameterObject;

@RestController
@RequestMapping("/api/system/users")
@Tag(name = "系统管理")
@FeatureApi({"user-assign-roles", "user-create", "user-deregister", "user-edit", "user-import", "user-reset-password", "user-toggle-status"})
public class SystemUserController {

    private final SystemUserService systemUserService;

    public SystemUserController(SystemUserService systemUserService) {
        this.systemUserService = systemUserService;
    }

    @Operation(summary = "获取用户列表")
    @GetMapping
    public ApiResponse<List<UserView>> list() {
        return ApiResponse.success("用户列表已加载", systemUserService.listUsers());
    }

    @Operation(summary = "用户分页列表",
            description = "支持关键字(账号/显示名称/手机号)、状态、机构、部门(含下级)与注册来源筛选;"
                + "左树选中节点经 scopeKey 复合键(inst:{id}/dept:{id}/unassigned:{id})收窄")
    @GetMapping("/page")
    public ApiResponse<PageResult<UserView>> page(@Valid @ParameterObject UserPageQuery query) {
        return ApiResponse.success("用户分页列表已加载", systemUserService.pageUsers(query));
    }

    @Operation(summary = "用户范围树",
            description = "用户管理左树:机构树+部门子树+未分配部门虚拟节点一次合成平铺行,"
                + "前端按 id/parentId 组树;可见范围平台管理员全量、其他账号本机构子树;"
                + "节点 id 是复合键,选中后原样作为分页接口 scopeKey 参数回传")
    @GetMapping("/scope-tree")
    public ApiResponse<List<UserScopeTreeNode>> scopeTree() {
        return ApiResponse.success("用户范围树已加载", systemUserService.scopeTree());
    }

    @Operation(summary = "创建用户")
    @PostMapping
    public ApiResponse<UserView> create(@Valid @RequestBody UserCreateRequest request) {
        return ApiResponse.success("用户已创建", systemUserService.createUser(request));
    }

    @Operation(summary = "更新用户")
    @PutMapping("/{id}")
    public ApiResponse<UserView> update(@PathVariable Long id, @Valid @RequestBody UserUpdateRequest request) {
        return ApiResponse.success("用户已更新", systemUserService.updateUser(id, request));
    }

    @FeatureApi("user-toggle-status")
    @Operation(summary = "启用或停用用户账号",
            description = "只切换状态，不重写资料字段；停用同时让该账号的会话失效")
    @PutMapping("/{id}/status")
    public ApiResponse<UserView> updateStatus(@PathVariable Long id,
                                              @Valid @RequestBody UserStatusUpdateRequest request) {
        return ApiResponse.success("用户状态已更新", systemUserService.updateUserStatus(id, request));
    }

    @Operation(summary = "重置用户密码")
    @PostMapping("/{id}/reset-password")
    public ApiResponse<ResetPasswordResponse> resetPassword(@PathVariable Long id) {
        return ApiResponse.success("密码已重置", systemUserService.resetPassword(id));
    }

    @Operation(summary = "更新用户角色")
    @PostMapping("/{id}/roles")
    public ApiResponse<UserView> updateRoles(@PathVariable Long id, @Valid @RequestBody UserRoleUpdateRequest request) {
        return ApiResponse.success("用户角色已更新", systemUserService.updateRoles(id, request));
    }

    @Operation(summary = "注销用户账号",
            description = "物理删除账号及其角色关联、注册凭证,并让业务档案解绑归属;账号必须先停用,不能注销自己或最后一个平台管理员")
    @DeleteMapping("/{id}")
    public ApiResponse<Void> deregister(@PathVariable Long id) {
        systemUserService.deregisterUser(id);
        return ApiResponse.success("账号已注销", null);
    }
}
