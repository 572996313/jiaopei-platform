package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

/**
 * 升级治理-项目台账视图。
 *
 * @param id            主键
 * @param projectCode   项目编码
 * @param projectName   项目名称
 * @param appVersion    当前 app 轨迁移版本
 * @param coreVersion   当前 core 轨迁移版本
 * @param lastUpgradeAt 最近升级验收时间
 * @param status        状态 active/disabled
 * @param remark        备注
 * @param deviationCount 偏差登记条数
 * @param createdAt     创建时间
 */
@Schema(description = "升级治理-项目台账视图")
public record UpgradeProjectView(
    @Schema(description = "主键") Long id,
    @Schema(description = "项目编码") String projectCode,
    @Schema(description = "项目名称") String projectName,
    @Schema(description = "当前 app 轨迁移版本") Integer appVersion,
    @Schema(description = "当前 core 轨迁移版本") Integer coreVersion,
    @Schema(description = "最近升级验收时间") LocalDateTime lastUpgradeAt,
    @Schema(description = "状态") String status,
    @Schema(description = "备注") String remark,
    @Schema(description = "偏差登记条数") long deviationCount,
    @Schema(description = "创建时间") LocalDateTime createdAt
) {
}
