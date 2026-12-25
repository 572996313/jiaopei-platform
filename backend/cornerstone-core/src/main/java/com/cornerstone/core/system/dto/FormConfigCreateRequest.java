package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "通用表单配置创建请求")
public record FormConfigCreateRequest(
    @NotBlank(message = "表单键不能为空")
    @Pattern(regexp = "^[a-z0-9][a-z0-9-]*:[a-z0-9][a-z0-9-]*$",
        message = "表单键仅支持小写字母、数字和中划线，格式为 资源:用途，如 system-operlogs:detail")
    @Size(max = 80, message = "表单键长度不能超过80个字符")
    @Schema(description = "表单唯一键，形如 资源:用途", requiredMode = Schema.RequiredMode.REQUIRED)
    String formKey,

    @NotBlank(message = "表单名称不能为空") @Size(max = 80, message = "表单名称长度不能超过80个字符")
    @Schema(description = "表单名称", requiredMode = Schema.RequiredMode.REQUIRED)
    String formName,

    @Size(max = 64, message = "分组名长度不能超过64个字符")
    @Schema(description = "分组名，用于管理页归类") String groupName,

    @Size(max = 64, message = "资源编码长度不能超过64个字符")
    @Schema(description = "所属资源编码，跨资源表单可为空") String resourceCode,

    @NotBlank(message = "表单模式不能为空") @Size(max = 16, message = "表单模式长度不能超过16个字符")
    @Schema(description = "表单模式 create新增/edit编辑/view只读/action动作",
        allowableValues = {"create", "edit", "view", "action"})
    String mode,

    @Size(max = 16, message = "容器类型长度不能超过16个字符")
    @Schema(description = "容器 dialog弹窗/drawer抽屉", allowableValues = {"dialog", "drawer"})
    String container,

    @NotBlank(message = "表单配置不能为空")
    @Schema(description = "表单配置 JSON", requiredMode = Schema.RequiredMode.REQUIRED)
    String configJson,

    @Size(max = 128, message = "提交权限码长度不能超过128个字符")
    @Schema(description = "提交按钮权限码，仅用于前端隐藏") String submitPermission,

    @Size(max = 1000, message = "提交功能键长度不能超过1000个字符")
    @Schema(description = "提交按钮所需页面功能键(逗号分隔,任一命中即可见)") String submitFeatureKeys,

    @NotBlank(message = "状态不能为空") @Size(max = 16, message = "状态长度不能超过16个字符")
    @Schema(description = "状态 active启用/disabled停用", allowableValues = {"active", "disabled"})
    String status,

    @Schema(description = "排序号") Integer sortNo,

    @Size(max = 500, message = "备注长度不能超过500个字符")
    @Schema(description = "备注") String remark
) {
}
