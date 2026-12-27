package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** 通用列表敏感字段明文查看结果。 */
@Schema(description = "敏感字段明文查看结果")
public record GenericListRevealResult(
    @Schema(description = "字段名") String field,
    @Schema(description = "明文字段值") String value
) {
}
