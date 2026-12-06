package com.cornerstone.core.system.controller;

import com.cornerstone.core.common.api.ApiResponse;
import com.cornerstone.core.auth.annotation.RequiresPermission;
import com.cornerstone.core.system.dto.RoleDataScopeDimensionView;
import com.cornerstone.core.system.dto.RoleDataScopeSchemeSaveRequest;
import com.cornerstone.core.system.dto.RoleDataScopeSchemeView;
import com.cornerstone.core.system.service.RoleDataScopeSchemeService;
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

/**
 * 角色数据范围方案维护。
 *
 * <p>读取给角色管理员看（选方案）；写入仅平台管理员（服务层校验），避免普通机构管理员
 * 改掉全局方案导致所有租户的数据范围一起变。</p>
 */
@RestController
@RequestMapping("/api/system/role-data-scope-schemes")
@Tag(name = "系统管理")
public class RoleDataScopeSchemeController {

    private final RoleDataScopeSchemeService schemeService;

    public RoleDataScopeSchemeController(RoleDataScopeSchemeService schemeService) {
        this.schemeService = schemeService;
    }

    @Operation(summary = "获取数据范围方案列表")
    @GetMapping
    @RequiresPermission("system:role:manage")
    public ApiResponse<List<RoleDataScopeSchemeView>> list() {
        return ApiResponse.success("数据范围方案已加载", schemeService.list());
    }

    @Operation(summary = "获取已注册的数据范围维度")
    @GetMapping("/dimensions")
    @RequiresPermission("system:role:manage")
    public ApiResponse<List<RoleDataScopeDimensionView>> dimensions() {
        return ApiResponse.success("数据范围维度已加载", schemeService.dimensions());
    }

    @Operation(summary = "创建数据范围方案")
    @PostMapping
    @RequiresPermission("system:role:manage")
    public ApiResponse<RoleDataScopeSchemeView> create(
        @Valid @RequestBody RoleDataScopeSchemeSaveRequest request) {
        return ApiResponse.success("数据范围方案已创建", schemeService.create(request));
    }

    @Operation(summary = "更新数据范围方案")
    @PutMapping("/{id}")
    @RequiresPermission("system:role:manage")
    public ApiResponse<RoleDataScopeSchemeView> update(
        @PathVariable Long id,
        @Valid @RequestBody RoleDataScopeSchemeSaveRequest request) {
        return ApiResponse.success("数据范围方案已更新", schemeService.update(id, request));
    }

    @Operation(summary = "删除数据范围方案")
    @DeleteMapping("/{id}")
    @RequiresPermission("system:role:manage")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        schemeService.delete(id);
        return ApiResponse.success("数据范围方案已删除", null);
    }
}
