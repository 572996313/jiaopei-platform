package com.cornerstone.core.system.controller;

import com.cornerstone.core.common.api.ApiResponse;
import com.cornerstone.core.system.dto.FeatureOverviewViews.FeatureOverviewView;
import com.cornerstone.core.system.service.PermissionOverviewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/system")
@Tag(name = "功能权限总览", description = "页面 → 功能 → 绑定接口/持有角色的只读聚合视图")
public class PermissionOverviewController {

    private final PermissionOverviewService permissionOverviewService;

    public PermissionOverviewController(PermissionOverviewService permissionOverviewService) {
        this.permissionOverviewService = permissionOverviewService;
    }

    @GetMapping("/permission-overview/features")
    @Operation(summary = "功能视角权限总览", description = "页面 → 功能 → 绑定接口/持有角色，并列出未绑定任何功能的写接口；仅需登录")
    public ApiResponse<FeatureOverviewView> featureOverview() {
        return ApiResponse.success("功能权限总览已加载", permissionOverviewService.featureOverview());
    }
}
