package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 已注册的数据范围维度，供方案编辑页勾选。维度由各业务模块的
 * {@code RoleDataScopeDimension} 提供，页面只能引用，不能手填。
 */
@Schema(description = "已注册的数据范围维度")
public record RoleDataScopeDimensionView(
    @Schema(description = "维度标识") String dimensionKey,
    @Schema(description = "维度中文名") String dimensionLabel,
    @Schema(description = "界面排序") Integer order
) {
}
