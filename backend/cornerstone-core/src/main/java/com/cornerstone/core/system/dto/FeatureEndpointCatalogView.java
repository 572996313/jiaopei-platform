package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "接口目录与未纳管写接口统计")
public record FeatureEndpointCatalogView(
    @Schema(description = "全部业务接口") List<FeatureEndpointView> endpoints,
    @Schema(description = "尚未绑定任何启用功能的写接口数量") Integer unboundWriteCount,
    @Schema(description = "可绑定到页面功能的通用列表资源") List<FeatureListResourceView> listResources
) {

    /** 兼容旧调用方：没有通用列表资源时返回空列表。 */
    public FeatureEndpointCatalogView(List<FeatureEndpointView> endpoints, Integer unboundWriteCount) {
        this(endpoints, unboundWriteCount, List.of());
    }
}
