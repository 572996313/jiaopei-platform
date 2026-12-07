package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 列表内启停：只改 status，不重写 config_json；version 用于并发兜底。 */
@Schema(description = "通用表单启停请求")
public record FormConfigStatusRequest(
    @NotBlank(message = "状态不能为空")
    @Size(max = 16, message = "状态长度不能超过16个字符")
    @Schema(description = "状态 active启用/disabled停用", allowableValues = {"active", "disabled"},
        requiredMode = Schema.RequiredMode.REQUIRED)
    String status,

    @NotNull(message = "版本号不能为空")
    @Schema(description = "乐观锁版本号，启停时必传", requiredMode = Schema.RequiredMode.REQUIRED)
    Integer version
) {
}
