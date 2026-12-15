package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.Map;

/**
 * 列表配置页左树:后台端菜单目录 + 各菜单已配置条数,一次请求给齐,
 * 避免树和数字来自两次查询时不同步。
 *
 * @param menus         后台端(portal=admin)的目录与页面节点,不含按钮
 * @param configCounts  菜单编码 → 该菜单直接关联的配置条数(目录节点由前端汇总子节点)
 * @param total         配置总条数(「全部列表配置」徽标)
 * @param unlinkedTotal 未挂菜单的配置条数(「未挂菜单的配置」徽标)
 */
@Schema(description = "列表配置页的菜单目录与归类条数")
public record ListConfigMenuCatalogView(
    @Schema(description = "后台端目录与页面节点") List<MenuView> menus,
    @Schema(description = "菜单编码 → 该菜单直接关联的配置条数") Map<String, Integer> configCounts,
    @Schema(description = "配置总条数") long total,
    @Schema(description = "未挂菜单的配置条数") long unlinkedTotal
) {
}
