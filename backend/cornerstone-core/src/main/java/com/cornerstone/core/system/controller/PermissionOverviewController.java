package com.cornerstone.core.system.controller;

import com.cornerstone.core.common.api.ApiResponse;
import com.cornerstone.core.system.dto.FeatureOverviewViews.FeatureOverviewView;
import com.cornerstone.core.system.dto.PermissionOptionView;
import com.cornerstone.core.system.dto.PermissionOverviewView;
import com.cornerstone.core.system.service.PermissionOverviewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/system")
@Tag(name = "功能权限总览", description = "权限码与接口/角色/按钮/菜单节点关系的只读聚合视图")
public class PermissionOverviewController {

    private final PermissionOverviewService permissionOverviewService;

    public PermissionOverviewController(PermissionOverviewService permissionOverviewService) {
        this.permissionOverviewService = permissionOverviewService;
    }

    @GetMapping("/permission-overview")
    @Operation(summary = "功能权限总览", description = "聚合权限码与受控接口、持有角色、列表按钮配置、菜单按钮节点的关系,仅需登录,不要求额外权限")
    public ApiResponse<PermissionOverviewView> overview() {
        return ApiResponse.success("权限总览已加载", permissionOverviewService.overview());
    }

    @GetMapping("/permission-overview/features")
    @Operation(summary = "功能视角权限总览", description = "页面 → 功能 → 绑定接口/持有角色，并列出未绑定任何功能的写接口；仅需登录")
    public ApiResponse<FeatureOverviewView> featureOverview() {
        return ApiResponse.success("功能权限总览已加载", permissionOverviewService.featureOverview());
    }

    @GetMapping("/permission-options")
    @Operation(summary = "权限码下拉选项", description = "全量可分配权限码(以 @RequiresPermission 注解扫描为权威源,合并启用菜单节点的中文名,按钮节点优先、页面节点其次),供角色弹窗预设权限、菜单节点权限码下拉、列表权限标签回显使用;仅需登录,不要求额外权限")
    public ApiResponse<List<PermissionOptionView>> options() {
        return ApiResponse.success("权限选项已加载", permissionOverviewService.permissionOptions());
    }
}
