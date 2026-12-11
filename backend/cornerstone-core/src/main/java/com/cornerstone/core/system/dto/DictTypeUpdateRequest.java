package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DictTypeUpdateRequest(
    @Schema(description = "字典类型名称", example = "示例类型", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "字典类型名称不能为空") @Size(max = 128, message = "字典类型名称长度不能超过128个字符") String typeName,
    @Schema(description = "字典分类(展示文本,可空;传空表示未分类)", example = "组织与场地")
    @Size(max = 64, message = "字典分类长度不能超过64个字符") String category,
    @Schema(description = "状态(active=启用,disabled=停用)", allowableValues = {"active", "disabled"}, requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "状态不能为空") @Size(max = 32, message = "状态长度不能超过32个字符") String status,
    @Schema(description = "备注")
    @Size(max = 500, message = "备注长度不能超过500个字符") String remark
) {
}
