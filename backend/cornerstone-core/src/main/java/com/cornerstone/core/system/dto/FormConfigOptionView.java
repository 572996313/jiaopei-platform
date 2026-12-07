package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 表单选择项：只含下拉选择需要的元数据，不带 config_json。
 * 列表配置编辑器用它做 formKey 下拉，因此不要求「表单配置维护」权限。
 */
@Schema(description = "通用表单选择项")
public record FormConfigOptionView(
    @Schema(description = "表单唯一键，形如 资源:用途") String formKey,
    @Schema(description = "表单名称") String formName,
    @Schema(description = "分组名") String groupName,
    @Schema(description = "所属资源编码，跨资源表单为空") String resourceCode,
    @Schema(description = "表单模式 create/edit/view/action") String mode,
    @Schema(description = "容器 dialog/drawer") String container
) {
}
