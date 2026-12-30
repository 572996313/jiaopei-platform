package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 升级治理-核对清单单条签核请求。
 *
 * @param checkResult 核对结论 CONFIRMED/RISKY/WAIVED
 * @param checkNote   核对备注
 */
@Schema(description = "升级治理-核对清单单条签核请求")
public record UpgradeOrderItemCheckRequest(
    @Schema(description = "核对结论(CONFIRMED=已确认无风险,RISKY=有风险需处理,WAIVED=摘出本次不执行)")
    @NotBlank(message = "核对结论不能为空")
    @Pattern(regexp = "CONFIRMED|RISKY|WAIVED", message = "核对结论只能是 CONFIRMED/RISKY/WAIVED")
    String checkResult,
    @Schema(description = "核对备注")
    @Size(max = 500, message = "核对备注长度不能超过500个字符")
    String checkNote
) {
}
