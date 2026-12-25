package com.cornerstone.core.system.controller;

import com.cornerstone.core.common.api.ApiResponse;
import com.cornerstone.core.system.dto.WorkbenchLayoutRequest;
import com.cornerstone.core.system.service.WorkbenchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户自助保存工作台布局。
 *
 * <p>挂在 /api/auth 命名空间下：只改调用者本人的偏好，按 AGENTS 口径免挂 @FeatureApi
 * （该前缀免检也免功能拦截，与头像自助保存同一类）；仍需登录，且服务层会校验该工作台是否属于当前用户角色。</p>
 */
@RestController
@RequestMapping("/api/auth/workbench")
@Tag(name = "工作台个人布局", description = "当前用户保存自己的工作台卡片排序与隐藏项")
public class WorkbenchLayoutController {

    private final WorkbenchService workbenchService;

    public WorkbenchLayoutController(WorkbenchService workbenchService) {
        this.workbenchService = workbenchService;
    }

    @Operation(summary = "保存当前用户的工作台布局",
        description = "个人布局按 order/hidden 卡片键数组存储；只写本人那一行，不影响其他用户")
    @PutMapping("/code/{workbenchCode}/my-layout")
    public ApiResponse<String> saveMyLayout(@PathVariable String workbenchCode,
                                            @Valid @RequestBody WorkbenchLayoutRequest request) {
        return ApiResponse.success("工作台布局已保存",
            workbenchService.saveMyLayout(workbenchCode, request));
    }
}
