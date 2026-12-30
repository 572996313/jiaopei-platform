package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

/**
 * 升级治理-项目偏差登记视图。
 *
 * @param id            主键
 * @param projectId     所属项目ID
 * @param deviationType 偏差类型 SCHEMA/CONFIG/CODE
 * @param targetName    偏差对象
 * @param description   偏差说明
 * @param createdAt     创建时间
 */
@Schema(description = "升级治理-项目偏差登记视图")
public record UpgradeDeviationView(
    @Schema(description = "主键") Long id,
    @Schema(description = "所属项目ID") Long projectId,
    @Schema(description = "偏差类型") String deviationType,
    @Schema(description = "偏差对象") String targetName,
    @Schema(description = "偏差说明") String description,
    @Schema(description = "创建时间") LocalDateTime createdAt
) {
}
