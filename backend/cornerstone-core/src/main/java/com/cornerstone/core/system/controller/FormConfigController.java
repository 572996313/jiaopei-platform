package com.cornerstone.core.system.controller;

import com.cornerstone.core.auth.annotation.RequiresPermission;
import com.cornerstone.core.common.api.ApiResponse;
import com.cornerstone.core.system.dto.FormConfigCreateRequest;
import com.cornerstone.core.system.dto.FormConfigDefinitionView;
import com.cornerstone.core.system.dto.FormConfigOptionView;
import com.cornerstone.core.system.dto.FormConfigStatusRequest;
import com.cornerstone.core.system.dto.FormConfigUpdateRequest;
import com.cornerstone.core.system.dto.FormConfigUsageView;
import com.cornerstone.core.system.dto.FormConfigView;
import com.cornerstone.core.system.dto.MenuView;
import com.cornerstone.core.system.service.FormConfigService;
import com.cornerstone.core.system.service.SystemMenuService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/system/form-configs")
@Tag(name = "通用表单配置", description = "详情、审批、跨资源编辑等多张表单的独立配置")
public class FormConfigController {

    private final FormConfigService formConfigService;
    private final SystemMenuService systemMenuService;

    public FormConfigController(FormConfigService formConfigService,
                                SystemMenuService systemMenuService) {
        this.formConfigService = formConfigService;
        this.systemMenuService = systemMenuService;
    }

    @Operation(summary = "按表单键批量取运行时定义", description = "供通用组件消费，仅需登录，返回启用的表单定义")
    @GetMapping("/definitions")
    public ApiResponse<Map<String, FormConfigDefinitionView>> definitions(
        @RequestParam(name = "keys") String keys) {
        List<String> list = Arrays.stream(keys.split(","))
            .map(String::trim)
            .filter(key -> !key.isEmpty())
            .toList();
        return ApiResponse.success("表单定义已加载", formConfigService.getDefinitions(list));
    }

    @Operation(summary = "获取启用中的表单选择项", description = "供列表配置编辑器选择 formKey，仅需登录，不含表单配置内容")
    @GetMapping("/options")
    public ApiResponse<List<FormConfigOptionView>> options(
        @RequestParam(name = "keyword", required = false) String keyword) {
        return ApiResponse.success("表单选择项已加载", formConfigService.listFormOptions(keyword));
    }

    @GetMapping("/menu-options")
    @RequiresPermission("system:form-config:manage")
    @Operation(summary = "获取表单配置可归类的菜单结构",
        description = "仅后台端(portal=admin)的目录与页面节点,不含按钮;供表单配置页按菜单归类使用。"
            + "与列表配置的 menu-options 分开挂权限,只有表单配置权限的角色也能加载左树")
    public ApiResponse<List<MenuView>> menuOptions() {
        return ApiResponse.success("菜单结构已加载", systemMenuService.listConfigMenuOptions());
    }

    @GetMapping
    @RequiresPermission("system:form-config:manage")
    @Operation(summary = "获取表单配置列表")
    public ApiResponse<List<FormConfigView>> list(
        @RequestParam(name = "keyword", required = false) String keyword,
        @RequestParam(name = "resourceCode", required = false) String resourceCode,
        @RequestParam(name = "mode", required = false) String mode,
        @RequestParam(name = "status", required = false) String status) {
        return ApiResponse.success("表单配置已加载",
            formConfigService.listFormConfigs(keyword, resourceCode, mode, status));
    }

    @PostMapping
    @RequiresPermission("system:form-config:manage")
    @Operation(summary = "创建表单配置")
    public ApiResponse<FormConfigView> create(@Valid @RequestBody FormConfigCreateRequest request) {
        return ApiResponse.success("表单配置已创建", formConfigService.createFormConfig(request));
    }

    @PutMapping("/{id}")
    @RequiresPermission("system:form-config:manage")
    @Operation(summary = "更新表单配置")
    public ApiResponse<FormConfigView> update(@PathVariable Long id,
                                              @Valid @RequestBody FormConfigUpdateRequest request) {
        return ApiResponse.success("表单配置已更新", formConfigService.updateFormConfig(id, request));
    }

    @PutMapping("/{id}/status")
    @RequiresPermission("system:form-config:manage")
    @Operation(summary = "启用或停用表单配置", description = "只切换状态，不重写表单配置内容")
    public ApiResponse<FormConfigView> updateStatus(@PathVariable Long id,
                                                    @Valid @RequestBody FormConfigStatusRequest request) {
        return ApiResponse.success("表单状态已更新", formConfigService.updateFormConfigStatus(id, request));
    }

    @GetMapping("/{id}/usages")
    @RequiresPermission("system:form-config:manage")
    @Operation(summary = "查询表单使用处", description = "返回引用该表单的列表配置按钮；为空表示可安全删除")
    public ApiResponse<List<FormConfigUsageView>> usages(@PathVariable Long id) {
        return ApiResponse.success("表单使用处已加载", formConfigService.findUsages(id));
    }

    @DeleteMapping("/{id}")
    @RequiresPermission("system:form-config:manage")
    @Operation(summary = "删除表单配置", description = "仍被列表动作引用时拒绝删除")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        formConfigService.deleteFormConfig(id);
        return ApiResponse.success("表单配置已删除", null);
    }
}
