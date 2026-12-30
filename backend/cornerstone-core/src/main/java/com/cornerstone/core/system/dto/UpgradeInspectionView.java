package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 升级治理三期：巡检记录视图（一次巡检的结果快照）。
 *
 * @param id           巡检记录ID
 * @param runAt        巡检时间
 * @param triggerType  触发方式 MANUAL=手动 SCHEDULED=定时
 * @param findingCount 发现条数
 * @param warnCount    其中待关注(WARN)条数
 * @param summary      巡检摘要
 * @param findings     发现项明细
 */
@Schema(description = "升级治理-巡检记录视图")
public record UpgradeInspectionView(
    @Schema(description = "巡检记录ID") Long id,
    @Schema(description = "巡检时间") LocalDateTime runAt,
    @Schema(description = "触发方式(MANUAL=手动,SCHEDULED=定时)") String triggerType,
    @Schema(description = "发现条数") int findingCount,
    @Schema(description = "其中待关注(WARN)条数") int warnCount,
    @Schema(description = "巡检摘要") String summary,
    @Schema(description = "发现项明细") List<UpgradeFindingView> findings
) {
}
