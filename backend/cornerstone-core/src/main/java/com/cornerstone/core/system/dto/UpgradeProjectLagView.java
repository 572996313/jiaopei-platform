package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

/**
 * 升级治理三期：滞后项目视图（项目当前版本落后于产品最新迁移档案）。
 *
 * @param projectId     项目ID
 * @param projectCode   项目编码
 * @param projectName   项目名称
 * @param appVersion    项目当前 app 轨版本
 * @param coreVersion   项目当前 core 轨版本
 * @param appLagCount   落后 app 轨迁移数
 * @param coreLagCount  落后 core 轨迁移数
 * @param lastUpgradeAt 最近升级验收时间
 */
@Schema(description = "升级治理-滞后项目视图")
public record UpgradeProjectLagView(
    @Schema(description = "项目ID") Long projectId,
    @Schema(description = "项目编码") String projectCode,
    @Schema(description = "项目名称") String projectName,
    @Schema(description = "项目当前 app 轨版本") Integer appVersion,
    @Schema(description = "项目当前 core 轨版本") Integer coreVersion,
    @Schema(description = "落后 app 轨迁移数") int appLagCount,
    @Schema(description = "落后 core 轨迁移数") int coreLagCount,
    @Schema(description = "最近升级验收时间") LocalDateTime lastUpgradeAt
) {
}
