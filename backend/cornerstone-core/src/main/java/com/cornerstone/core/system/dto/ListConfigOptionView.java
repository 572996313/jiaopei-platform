package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "列表配置下拉选项(菜单驱动页面的组件参数选择)")
public record ListConfigOptionView(
    @Schema(description = "配置主键,供管理页按 id 取完整配置") Long id,
    @Schema(description = "资源编码,作为通用列表页的 resourceCode 参数") String resourceCode,
    @Schema(description = "资源名称") String resourceName,
    @Schema(description = "关联菜单编码,用于提示配置归属") String menuCode,
    @Schema(description = "状态(active=启用,disabled=停用)") String status,
    @Schema(description = "页面壳的 paged 标记:显式 paged=false(全量列表)才允许当左树;"
        + "true=显式分页,null=未配置(按默认分页渲染)或 page_json 非法") Boolean paged
) {
}
