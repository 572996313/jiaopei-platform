package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 表单使用处：某条列表配置的某个按钮通过 actionType=form + formKey 引用了该表单。
 * 删除守卫与「使用处」弹窗共用这份数据。
 */
@Schema(description = "通用表单使用处")
public record FormConfigUsageView(
    @Schema(description = "列表配置主键") Long listConfigId,
    @Schema(description = "列表资源编码") String resourceCode,
    @Schema(description = "列表资源名称") String resourceName,
    @Schema(description = "关联菜单编码") String menuCode,
    @Schema(description = "列表配置状态 active/disabled") String listStatus,
    @Schema(description = "动作名") String action,
    @Schema(description = "按钮文案") String actionLabel,
    @Schema(description = "按钮位置 toolbar/row") String position,
    @Schema(description = "动作类型，通常为 form") String actionType
) {
}
