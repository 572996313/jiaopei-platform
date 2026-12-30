package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "可登记的物理表或视图")
public record DynamicTableAvailableView(
    @Schema(description = "物理表名或视图名") String tableName,
    @Schema(description = "表/视图注释") String tableComment,
    @Schema(description = "是否已被登记") boolean registered,
    @Schema(description = "是否是视图（true=只能按只读视图登记）") boolean view
) {
}
