package com.cornerstone.core.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import io.swagger.v3.oas.annotations.media.Schema;

/** 列表内启停：只改账号状态，不重写资料字段。 */
@Schema(description = "用户账号启停请求")
public record UserStatusUpdateRequest(
    @NotBlank(message = "状态不能为空")
    @Size(max = 32, message = "状态长度不能超过32个字符")
    @Schema(description = "状态 active启用/disabled停用", allowableValues = {"active", "disabled"},
        requiredMode = Schema.RequiredMode.REQUIRED)
    String status
) {
}
