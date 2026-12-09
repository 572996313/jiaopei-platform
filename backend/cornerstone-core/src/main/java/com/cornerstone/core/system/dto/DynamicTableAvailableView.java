package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "可登记的物理表")
public record DynamicTableAvailableView(
    @Schema(description = "物理表名") String tableName,
    @Schema(description = "表注释") String tableComment,
    @Schema(description = "是否已被登记") boolean registered
) {
}
