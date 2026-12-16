package com.cornerstone.core.system.controller;

import com.cornerstone.core.auth.annotation.RequiresPermission;
import com.cornerstone.core.common.api.ApiResponse;
import com.cornerstone.core.system.dto.WorkbenchCreateRequest;
import com.cornerstone.core.system.dto.WorkbenchMineView;
import com.cornerstone.core.system.dto.WorkbenchUpdateRequest;
import com.cornerstone.core.system.dto.WorkbenchView;
import com.cornerstone.core.system.service.WorkbenchService;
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

@RestController
@RequestMapping("/api/system/workbenches")
@Tag(name = "工作台配置", description = "可配置工作台的定义、卡片、角色绑定与用户布局")
public class WorkbenchController {

    private final WorkbenchService workbenchService;

    public WorkbenchController(WorkbenchService workbenchService) {
        this.workbenchService = workbenchService;
    }

    @Operation(summary = "获取当前用户可用工作台",
        description = "按当前用户角色请求期解析可用工作台(去重、按优先级排序)，无绑定时回退默认工作台，平台管理员返回全部启用工作台；附带卡片列表与本人布局。仅需登录，不要求配置权限")
    @GetMapping("/mine")
    public ApiResponse<List<WorkbenchMineView>> mine() {
        return ApiResponse.success("工作台已加载", workbenchService.mine());
    }

    @Operation(summary = "按编码取当前用户可访问的工作台定义",
        description = "用户侧读取工作台完整定义；当前账号无权访问时拒绝")
    @GetMapping("/code/{workbenchCode}")
    public ApiResponse<WorkbenchView> getByCode(@PathVariable String workbenchCode) {
        return ApiResponse.success("工作台定义已加载",
            workbenchService.getByCodeForCurrentUser(workbenchCode));
    }

    @GetMapping
    @RequiresPermission("system:workbench:manage")
    @Operation(summary = "获取全部工作台配置",
        description = "管理侧列表，含卡片与角色绑定；需工作台配置权限")
    public ApiResponse<List<WorkbenchView>> list() {
        return ApiResponse.success("工作台配置已加载", workbenchService.listWorkbenches());
    }

    @GetMapping("/{id}")
    @RequiresPermission("system:workbench:manage")
    @Operation(summary = "获取工作台配置详情", description = "含卡片列表与角色绑定，供管理页编辑")
    public ApiResponse<WorkbenchView> detail(@PathVariable Long id) {
        return ApiResponse.success("工作台配置已加载", workbenchService.getWorkbench(id));
    }

    @PostMapping
    @RequiresPermission("system:workbench:manage")
    @Operation(summary = "创建工作台")
    public ApiResponse<WorkbenchView> create(@Valid @RequestBody WorkbenchCreateRequest request) {
        return ApiResponse.success("工作台已创建", workbenchService.createWorkbench(request));
    }

    @PutMapping("/{id}")
    @RequiresPermission("system:workbench:manage")
    @Operation(summary = "更新工作台", description = "卡片与角色绑定为整体替换；设为默认时清掉其它工作台的默认标记")
    public ApiResponse<WorkbenchView> update(@PathVariable Long id,
                                             @Valid @RequestBody WorkbenchUpdateRequest request) {
        return ApiResponse.success("工作台已更新", workbenchService.updateWorkbench(id, request));
    }

    @DeleteMapping("/{id}")
    @RequiresPermission("system:workbench:manage")
    @Operation(summary = "删除工作台", description = "默认工作台不允许删除；删除时清掉其卡片与角色绑定")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        workbenchService.deleteWorkbench(id);
        return ApiResponse.success("工作台已删除", null);
    }
}
