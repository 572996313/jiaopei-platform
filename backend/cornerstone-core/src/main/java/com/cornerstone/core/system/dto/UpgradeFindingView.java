package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 升级治理三期：巡检发现项（看板与巡检记录共用）。
 *
 * <p>发现项只摆事实：级别 WARN = 待关注，INFO = 提示；带 projectId / orderId 的
 * 可点回对应页面处理。巡检与看板都是只读对账，不改任何业务数据。</p>
 *
 * @param code      发现类型编码（ARCHIVE_VIOLATION / ARCHIVE_DESTRUCTIVE / PROJECT_LAG /
 *                  ORDER_ITEM_RISKY / ORDER_OVERDUE / RULE_DISABLED / ARCHIVE_EMPTY / NO_PROJECT）
 * @param level     级别 WARN=待关注 INFO=提示
 * @param title     发现标题
 * @param detail    发现说明
 * @param projectId 关联项目ID（可空）
 * @param orderId   关联升级工单ID（可空）
 */
@Schema(description = "升级治理-巡检发现项")
public record UpgradeFindingView(
    @Schema(description = "发现类型编码") String code,
    @Schema(description = "级别(WARN=待关注,INFO=提示)", allowableValues = {"WARN", "INFO"}) String level,
    @Schema(description = "发现标题") String title,
    @Schema(description = "发现说明") String detail,
    @Schema(description = "关联项目ID") Long projectId,
    @Schema(description = "关联升级工单ID") Long orderId
) {
}
