package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 升级治理三期：检查规则保存请求（规则键由代码实现绑定，不可改、不可新增）。
 *
 * @param ruleName    规则名称
 * @param description 规则说明
 * @param severity    严重度 BLOCK/WARN
 * @param enabled     是否启用
 * @param sortNo      排序
 * @param remark      备注
 */
@Schema(description = "升级治理-检查规则保存请求")
public record UpgradeRuleSaveRequest(
    @Schema(description = "规则名称")
    @NotBlank(message = "规则名称不能为空")
    @Size(max = 64, message = "规则名称长度不能超过64个字符")
    String ruleName,
    @Schema(description = "规则说明")
    @Size(max = 500, message = "规则说明长度不能超过500个字符")
    String description,
    @Schema(description = "严重度(BLOCK=阻断计违规,WARN=提醒不计违规)", allowableValues = {"BLOCK", "WARN"})
    @Pattern(regexp = "BLOCK|WARN", message = "严重度只能是 BLOCK 或 WARN")
    String severity,
    @Schema(description = "是否启用")
    Boolean enabled,
    @Schema(description = "排序")
    @Min(value = 0, message = "排序不能为负数")
    Integer sortNo,
    @Schema(description = "备注")
    @Size(max = 500, message = "备注长度不能超过500个字符")
    String remark
) {
}
