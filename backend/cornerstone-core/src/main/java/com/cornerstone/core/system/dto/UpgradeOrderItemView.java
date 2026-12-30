package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

/**
 * 升级治理-升级工单核对清单明细视图（建单时从迁移档案逐条快照）。
 *
 * @param id           主键
 * @param orderId      所属工单ID
 * @param track        迁移轨道 app/core
 * @param version      迁移版本号
 * @param title        迁移标题
 * @param category     迁移主分类 SEED/FIX/SEED_FIX/BREAK/DDL/DML
 * @param seedTables   涉及的种子表（逗号分隔）
 * @param violations   违规语句数
 * @param destructive  是否含破坏性DDL
 * @param checkResult  核对结论 PENDING/CONFIRMED/RISKY/WAIVED
 * @param checkNote    核对备注
 * @param checkedBy    核对人ID
 * @param checkedAt    核对时间
 */
@Schema(description = "升级治理-升级工单核对清单明细视图")
public record UpgradeOrderItemView(
    @Schema(description = "主键") Long id,
    @Schema(description = "所属工单ID") Long orderId,
    @Schema(description = "迁移轨道") String track,
    @Schema(description = "迁移版本号") Integer version,
    @Schema(description = "迁移标题") String title,
    @Schema(description = "迁移主分类") String category,
    @Schema(description = "涉及的种子表") String seedTables,
    @Schema(description = "违规语句数") Integer violations,
    @Schema(description = "是否含破坏性DDL") Boolean destructive,
    @Schema(description = "核对结论") String checkResult,
    @Schema(description = "核对备注") String checkNote,
    @Schema(description = "核对人ID") Long checkedBy,
    @Schema(description = "核对时间") LocalDateTime checkedAt
) {
}
