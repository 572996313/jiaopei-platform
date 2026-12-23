package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * 数据范围资源配置视图：维度目录、可选数字列、代码默认绑定与当前生效绑定。
 *
 * @param tableId         动态表登记ID（代码声明的业务表为空）
 * @param tableCode       动态表编码（代码声明的业务表为空串）
 * @param physicalTable   物理表名（同时作为资源键）
 * @param tableName       资源显示名称
 * @param resourceKey     数据范围资源键
 * @param label           资源展示名称
 * @param configured      当前是否已有页面配置
 * @param codeDeclared    是否已由代码声明（页面配置保存后会覆盖代码默认）
 * @param dimensions      可配置的维度及各自开放的收窄方式
 * @param columns         物理表中可选的数字列
 * @param defaultBindings 代码声明默认绑定（动态表为空列表）
 * @param bindings        当前已保存的页面绑定
 */
@Schema(description = "数据范围资源配置")
public record DataScopeConfigView(
    @Schema(description = "动态表登记ID") Long tableId,
    @Schema(description = "动态表编码") String tableCode,
    @Schema(description = "物理表名（资源键）") String physicalTable,
    @Schema(description = "资源显示名称") String tableName,
    @Schema(description = "数据范围资源键") String resourceKey,
    @Schema(description = "资源展示名称") String label,
    @Schema(description = "是否已有页面配置") boolean configured,
    @Schema(description = "是否由代码声明") boolean codeDeclared,
    @Schema(description = "可配置维度") List<DataScopeConfigDimensionView> dimensions,
    @Schema(description = "可选数字列") List<DynamicColumnView> columns,
    @Schema(description = "代码声明默认绑定") List<DataScopeConfigBindingView> defaultBindings,
    @Schema(description = "当前页面绑定") List<DataScopeConfigBindingView> bindings
) {
}
