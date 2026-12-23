package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * 保存动态表数据范围配置的请求：整体替换该资源的维度绑定。
 *
 * @param bindings 维度绑定列表，至少一条
 */
@Schema(description = "保存数据范围配置请求")
public record DataScopeConfigSaveRequest(
    @Schema(description = "维度绑定列表") List<Binding> bindings
) {

    /**
     * 单条维度绑定。
     *
     * @param dimensionKey  维度标识
     * @param column        物理归属列名
     * @param mode          收窄方式（DIRECT/INCLUDING_NULL/WITH_ALL_SENTINEL）
     * @param sentinelValue 哨兵值（仅哨兵列模式必填）
     */
    @Schema(description = "维度绑定请求")
    public record Binding(
        @Schema(description = "维度标识") String dimensionKey,
        @Schema(description = "物理归属列名") String column,
        @Schema(description = "收窄方式") String mode,
        @Schema(description = "哨兵值（仅哨兵列模式）") Long sentinelValue
    ) {
    }
}
