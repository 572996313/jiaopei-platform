package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

/**
 * 升级治理三期：检查规则视图。
 *
 * @param id          主键
 * @param ruleKey     规则键（与代码检查实现一一对应，不可改）
 * @param ruleName    规则名称
 * @param description 规则说明
 * @param severity    严重度 BLOCK=阻断计违规 WARN=提醒不计违规
 * @param enabled     是否启用
 * @param sortNo      排序
 * @param remark      备注
 * @param updatedAt   更新时间
 */
@Schema(description = "升级治理-检查规则视图")
public record UpgradeRuleView(
    @Schema(description = "主键") Long id,
    @Schema(description = "规则键(与代码检查实现一一对应,不可改)") String ruleKey,
    @Schema(description = "规则名称") String ruleName,
    @Schema(description = "规则说明") String description,
    @Schema(description = "严重度(BLOCK=阻断计违规,WARN=提醒不计违规)") String severity,
    @Schema(description = "是否启用") boolean enabled,
    @Schema(description = "排序") int sortNo,
    @Schema(description = "备注") String remark,
    @Schema(description = "更新时间") LocalDateTime updatedAt
) {
}
