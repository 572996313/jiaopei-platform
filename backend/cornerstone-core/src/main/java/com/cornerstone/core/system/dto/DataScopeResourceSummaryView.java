package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * 数据范围资源列表条目：汇总代码声明与动态表资源，并给出当前生效绑定。
 *
 * @param resourceKey       资源键（物理表名）
 * @param label             资源展示名称
 * @param codeDeclared      是否由代码声明
 * @param dynamicTable      是否为已登记的动态表
 * @param configured        是否已有页面配置（代码资源表示已覆盖代码默认）
 * @param effectiveBindings 当前生效的维度绑定（有页面配置取页面配置，否则取代码默认）
 */
@Schema(description = "数据范围资源列表条目")
public record DataScopeResourceSummaryView(
    @Schema(description = "资源键（物理表名）") String resourceKey,
    @Schema(description = "资源展示名称") String label,
    @Schema(description = "是否由代码声明") boolean codeDeclared,
    @Schema(description = "是否为已登记动态表") boolean dynamicTable,
    @Schema(description = "是否已有页面配置") boolean configured,
    @Schema(description = "当前生效绑定") List<DataScopeConfigBindingView> effectiveBindings
) {
}
