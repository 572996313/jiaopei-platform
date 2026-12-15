package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 字典引用位置：某个字典类型被哪条列表配置、表单字段或选项数据源引用。
 * 字典管理页的「查看引用」抽屉与删除守卫共用这份数据。
 *
 * @param sourceType     来源类型（list-column 列表列 / list-query 列表筛选 / list-form 列表表单 /
 *                       form-field 通用表单字段 / data-source 选项数据源）
 * @param sourceTypeName 来源中文名，直接用于界面展示
 * @param configId       来源配置主键（列表配置 / 表单配置 / 数据源）
 * @param sourceCode     资源编码或表单键
 * @param sourceName     资源名称或表单名称
 * @param menuCode       列表配置关联的菜单编码；表单与数据源为空
 * @param status         来源配置状态 active/disabled
 * @param location       具体位置，如「状态（status）」「字段：学员状态」
 */
@Schema(description = "字典引用位置")
public record DictUsageView(
    @Schema(description = "来源类型") String sourceType,
    @Schema(description = "来源类型中文名") String sourceTypeName,
    @Schema(description = "来源配置主键") Long configId,
    @Schema(description = "资源编码或表单键") String sourceCode,
    @Schema(description = "资源名称或表单名称") String sourceName,
    @Schema(description = "关联菜单编码") String menuCode,
    @Schema(description = "来源配置状态") String status,
    @Schema(description = "具体位置") String location
) {
}
