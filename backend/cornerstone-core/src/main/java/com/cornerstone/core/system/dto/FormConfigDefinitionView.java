package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "通用表单运行时定义")
public record FormConfigDefinitionView(
    @Schema(description = "表单唯一键，形如 资源:用途") String formKey,
    @Schema(description = "表单名称") String formName,
    @Schema(description = "表单模式 create/edit/view/action") String mode,
    @Schema(description = "容器 dialog/drawer") String container,
    @Schema(description = "表单配置 JSON") String configJson,
    @Schema(description = "提交按钮权限码，仅用于前端隐藏") String submitPermission,
    @Schema(description = "提交按钮所需页面功能键(逗号分隔,任一命中即可见)") String submitFeatureKeys
) {
}
