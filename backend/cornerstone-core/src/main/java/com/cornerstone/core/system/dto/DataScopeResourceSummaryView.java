package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * 数据范围资源列表条目：汇总业务表资源与已登记动态表，并给出当前生效绑定。
 *
 * @param resourceKey       资源键（物理表名）
 * @param label             资源展示名称
 * @param dynamicTable      是否为已登记的动态表
 * @param configured        是否已有数据范围配置
 * @param effectiveBindings 当前生效的维度绑定
 */
@Schema(description = "数据范围资源列表条目")
public record DataScopeResourceSummaryView(
    @Schema(description = "资源键（物理表名）") String resourceKey,
    @Schema(description = "资源展示名称") String label,
    @Schema(description = "是否为已登记动态表") boolean dynamicTable,
    @Schema(description = "是否已有配置") boolean configured,
    @Schema(description = "当前生效绑定") List<DataScopeConfigBindingView> effectiveBindings
) {
}
