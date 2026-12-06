package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * 数据范围方案保存请求。方案只决定「参与哪些维度」，不提供「不限制」开关。
 */
@Schema(description = "角色数据范围方案保存请求")
public record RoleDataScopeSchemeSaveRequest(
    @Schema(description = "方案编码；仅创建时使用，创建后不可改")
    @NotBlank(message = "方案编码不能为空")
    @Pattern(regexp = "[A-Za-z0-9_]+", message = "方案编码只能包含字母、数字和下划线")
    @Size(max = 64, message = "方案编码长度不能超过64个字符")
    String schemeCode,
    @Schema(description = "方案名称")
    @NotBlank(message = "方案名称不能为空")
    @Size(max = 128, message = "方案名称长度不能超过128个字符")
    String schemeName,
    @Schema(description = "适用端；留空表示其他端的兜底方案")
    @Size(max = 32, message = "适用端长度不能超过32个字符")
    String appliesPortal,
    @Schema(description = "给管理员看的说明")
    @Size(max = 500, message = "说明长度不能超过500个字符")
    String schemeHint,
    @Schema(description = "是否端默认方案") Boolean isDefault,
    @Schema(description = "状态 active/disabled") @Size(max = 32, message = "状态长度不能超过32个字符")
    String status,
    @Schema(description = "排序") Integer sortOrder,
    @Schema(description = "包含的维度标识；必须来自已注册维度") List<String> dimensionKeys
) {
}
