package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

/**
 * 升级治理-升级工单视图（列表行）。
 *
 * @param id               主键
 * @param projectId        项目ID
 * @param projectName      项目名称（建单时快照）
 * @param fromAppVersion   升级前 app 轨版本（建单时快照）
 * @param fromCoreVersion  升级前 core 轨版本（建单时快照）
 * @param targetAppVersion 目标 app 轨版本
 * @param targetCoreVersion 目标 core 轨版本
 * @param status           工单状态
 * @param checklistDoneAt  核对完成时间
 * @param replayVerifiedAt 回放验证时间
 * @param executedAt       执行时间
 * @param acceptedAt       验收时间
 * @param cancelledAt      取消时间
 * @param remark           备注
 * @param itemTotal        核对清单总条数
 * @param itemPending      待核对条数
 * @param itemRisky        有风险条数
 * @param createdAt        创建时间
 */
@Schema(description = "升级治理-升级工单视图")
public record UpgradeOrderView(
    @Schema(description = "主键") Long id,
    @Schema(description = "项目ID") Long projectId,
    @Schema(description = "项目名称") String projectName,
    @Schema(description = "升级前 app 轨版本") Integer fromAppVersion,
    @Schema(description = "升级前 core 轨版本") Integer fromCoreVersion,
    @Schema(description = "目标 app 轨版本") Integer targetAppVersion,
    @Schema(description = "目标 core 轨版本") Integer targetCoreVersion,
    @Schema(description = "工单状态") String status,
    @Schema(description = "核对完成时间") LocalDateTime checklistDoneAt,
    @Schema(description = "回放验证时间") LocalDateTime replayVerifiedAt,
    @Schema(description = "执行时间") LocalDateTime executedAt,
    @Schema(description = "验收时间") LocalDateTime acceptedAt,
    @Schema(description = "取消时间") LocalDateTime cancelledAt,
    @Schema(description = "备注") String remark,
    @Schema(description = "核对清单总条数") int itemTotal,
    @Schema(description = "待核对条数") int itemPending,
    @Schema(description = "有风险条数") int itemRisky,
    @Schema(description = "创建时间") LocalDateTime createdAt
) {
}
