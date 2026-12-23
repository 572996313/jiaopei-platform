package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 页面上保存的一个维度绑定。
 *
 * @param dimensionKey  维度标识
 * @param column        物理归属列名
 * @param mode          收窄方式
 * @param sentinelValue 哨兵值（仅哨兵列模式有值）
 */
@Schema(description = "数据范围维度绑定")
public record DataScopeConfigBindingView(
    @Schema(description = "维度标识") String dimensionKey,
    @Schema(description = "物理列名") String column,
    @Schema(description = "收窄方式") String mode,
    @Schema(description = "哨兵值（仅哨兵列模式）") Long sentinelValue
) {
}
