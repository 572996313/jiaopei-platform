package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 动态表字段视图：由 INFORMATION_SCHEMA.COLUMNS 推导，不落库。
 *
 * @param columnName       物理列名
 * @param prop             前端字段名（下划线转驼峰）
 * @param label            显示名称（优先取列注释）
 * @param dataType         归一化类型 text/number/date/datetime/boolean/unsupported
 * @param columnType       原始列类型，如 varchar(64)
 * @param nullable         是否可空
 * @param primaryKey       是否主键
 * @param autoIncrement    是否自增
 * @param hasDefault       是否有默认值
 * @param maxLength        字符最大长度
 * @param numericPrecision 数字精度
 * @param numericScale     小数位数
 * @param reserved         是否系统托管列（id/状态时间/审计/删除），不可直接写
 * @param supported        是否支持通用接口读写
 * @param searchable       是否参与关键字模糊搜索
 * @param sortable         是否可作为排序字段
 * @param filterable       是否可作为筛选字段
 * @param writable         是否可由新增/编辑 payload 写入
 */
@Schema(description = "动态表字段")
public record DynamicColumnView(
    @Schema(description = "物理列名") String columnName,
    @Schema(description = "前端字段名（驼峰）") String prop,
    @Schema(description = "显示名称") String label,
    @Schema(description = "归一化类型 text/number/date/datetime/boolean/unsupported") String dataType,
    @Schema(description = "原始列类型") String columnType,
    @Schema(description = "是否可空") boolean nullable,
    @Schema(description = "是否主键") boolean primaryKey,
    @Schema(description = "是否自增") boolean autoIncrement,
    @Schema(description = "是否有默认值") boolean hasDefault,
    @Schema(description = "字符最大长度") Long maxLength,
    @Schema(description = "数字精度") Integer numericPrecision,
    @Schema(description = "小数位数") Integer numericScale,
    @Schema(description = "是否系统托管列") boolean reserved,
    @Schema(description = "是否支持接口读写") boolean supported,
    @Schema(description = "是否参与关键字搜索") boolean searchable,
    @Schema(description = "是否可排序") boolean sortable,
    @Schema(description = "是否可作为筛选字段") boolean filterable,
    @Schema(description = "是否可写入") boolean writable
) {
}
