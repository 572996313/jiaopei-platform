package com.cornerstone.core.system.controller;

import com.cornerstone.core.common.api.ApiResponse;
import com.cornerstone.core.system.dto.PermissionInsightViews.PermissionExplainView;
import com.cornerstone.core.system.dto.PermissionInsightViews.PermissionProfileView;
import com.cornerstone.core.system.service.PermissionInsightService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 权限洞察：页面权限档案 + 权限解释器（只读）。
 *
 * <p>把三层权限（页面入口 / 页面功能 / 数据范围守卫）在一处摊开：
 * 档案回答「每个页面被哪些权限管着」，解释器回答「某个账号在某个页面实际能看到什么」。
 * 访问门槛在服务层判定：平台管理员或持有「授权页面与功能」功能的账号。</p>
 */
@RestController
@RequestMapping("/api/system/permission-insight")
@Tag(name = "权限洞察", description = "页面权限档案与账号可见范围解释（只读）")
public class PermissionInsightController {

    private final PermissionInsightService permissionInsightService;

    public PermissionInsightController(PermissionInsightService permissionInsightService) {
        this.permissionInsightService = permissionInsightService;
    }

    @GetMapping("/profile")
    @Operation(summary = "页面权限档案",
        description = "整站页面逐个列出：能进入的角色、页面功能与接口绑定数、数据范围守卫登记情况、未绑定读接口")
    public ApiResponse<PermissionProfileView> profile() {
        return ApiResponse.success("页面权限档案已加载", permissionInsightService.profile());
    }

    @GetMapping("/explain")
    @Operation(summary = "解释账号可见范围",
        description = "按目标账号与页面给出决策链：能否进入页面、可用的页面功能、各数据范围维度的生效档位与白名单、预计可见行数")
    public ApiResponse<PermissionExplainView> explain(@RequestParam Long userId,
                                                      @RequestParam String menuCode) {
        return ApiResponse.success("权限解释完成", permissionInsightService.explain(userId, menuCode));
    }
}
