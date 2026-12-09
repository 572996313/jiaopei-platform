package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "动态单表登记启停请求")
public record DynamicTableStatusRequest(

    @NotBlank(message = "状态不能为空")
    @Size(max = 16, message = "状态长度不能超过16个字符")
    @Schema(description = "状态 active启用/disabled停用", allowableValues = {"active", "disabled"},
        requiredMode = Schema.RequiredMode.REQUIRED)
    String status
) {
}
