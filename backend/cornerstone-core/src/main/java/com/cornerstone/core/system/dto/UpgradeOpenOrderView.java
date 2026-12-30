package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

/**
 * 升级治理三期：未闭环升级工单视图（看板用，带滞留天数与超期标记）。
 *
 * @param orderId          工单ID
 * @param projectId        项目ID
 * @param projectName      项目名称
 * @param status           工单状态
 * @param targetAppVersion 目标 app 轨版本
 * @param targetCoreVersion 目标 core 轨版本
 * @param itemTotal        核对清单总条数
 * @param itemPending      待核对条数
 * @param itemRisky        有风险条数
 * @param ageDays          建单至今滞留天数
 * @param overdue          是否超期滞留（超过 {@code OVERDUE_DAYS} 天）
 * @param createdAt        建单时间
 */
@Schema(description = "升级治理-未闭环升级工单视图")
public record UpgradeOpenOrderView(
    @Schema(description = "工单ID") Long orderId,
    @Schema(description = "项目ID") Long projectId,
    @Schema(description = "项目名称") String projectName,
    @Schema(description = "工单状态") String status,
    @Schema(description = "目标 app 轨版本") Integer targetAppVersion,
    @Schema(description = "目标 core 轨版本") Integer targetCoreVersion,
    @Schema(description = "核对清单总条数") int itemTotal,
    @Schema(description = "待核对条数") int itemPending,
    @Schema(description = "有风险条数") int itemRisky,
    @Schema(description = "建单至今滞留天数") long ageDays,
    @Schema(description = "是否超期滞留") boolean overdue,
    @Schema(description = "建单时间") LocalDateTime createdAt
) {
}
