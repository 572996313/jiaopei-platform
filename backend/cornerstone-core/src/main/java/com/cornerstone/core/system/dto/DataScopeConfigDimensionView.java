package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * 页面配置可选的一个数据范围维度。
 *
 * @param dimensionKey   维度标识
 * @param dimensionLabel 维度中文名
 * @param supportedModes 该维度开放的收窄方式（DIRECT/INCLUDING_NULL/WITH_ALL_SENTINEL）
 */
@Schema(description = "数据范围可配置维度")
public record DataScopeConfigDimensionView(
    @Schema(description = "维度标识") String dimensionKey,
    @Schema(description = "维度中文名") String dimensionLabel,
    @Schema(description = "开放的收窄方式") List<String> supportedModes
) {
}
