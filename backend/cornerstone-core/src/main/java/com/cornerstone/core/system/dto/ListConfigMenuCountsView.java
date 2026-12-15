package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Map;

/**
 * 列表配置按菜单归类的条数统计:左树徽标与「全部/未挂菜单」条数由它提供,
 * 不再依赖右表分页数据在前端 join。
 *
 * @param configCounts  菜单编码 → 该菜单直接关联的配置条数(未出现的编码即 0)
 * @param total         配置总条数
 * @param unlinkedTotal 未挂菜单的配置条数(未关联 + 关联的菜单已删除/不是页面节点)
 */
@Schema(description = "列表配置按菜单归类的条数统计")
public record ListConfigMenuCountsView(
    @Schema(description = "菜单编码 → 该菜单直接关联的配置条数") Map<String, Integer> configCounts,
    @Schema(description = "配置总条数") long total,
    @Schema(description = "未挂菜单的配置条数") long unlinkedTotal
) {
}
