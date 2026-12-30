package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

/**
 * 升级治理三期：种子表清单视图。
 *
 * @param id          主键
 * @param tableName   种子表名
 * @param description 说明
 * @param createdAt   登记时间
 */
@Schema(description = "升级治理-种子表清单视图")
public record UpgradeSeedTableView(
    @Schema(description = "主键") Long id,
    @Schema(description = "种子表名") String tableName,
    @Schema(description = "说明(该表上的行承载哪些项目定制)") String description,
    @Schema(description = "登记时间") LocalDateTime createdAt
) {
}
