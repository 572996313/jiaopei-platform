package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 升级治理三期：违规迁移视图（迁移档案中违规数大于 0 的行）。
 *
 * @param archiveId       迁移档案ID
 * @param track           轨道 app/core
 * @param version         版本号
 * @param fileName        迁移文件名
 * @param title           脚本描述段
 * @param category        主分类
 * @param violations      违规语句数
 * @param violationDetail 违规语句摘要
 * @param destructive     是否含破坏性 DDL
 */
@Schema(description = "升级治理-违规迁移视图")
public record UpgradeViolationMigrationView(
    @Schema(description = "迁移档案ID") Long archiveId,
    @Schema(description = "轨道(app=应用业务,core=底座)") String track,
    @Schema(description = "版本号") Integer version,
    @Schema(description = "迁移文件名") String fileName,
    @Schema(description = "脚本描述段") String title,
    @Schema(description = "主分类") String category,
    @Schema(description = "违规语句数") Integer violations,
    @Schema(description = "违规语句摘要") String violationDetail,
    @Schema(description = "是否含破坏性 DDL") boolean destructive
) {
}
