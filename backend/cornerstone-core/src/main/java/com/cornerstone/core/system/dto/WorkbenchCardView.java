package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "工作台卡片视图")
public record WorkbenchCardView(
    @Schema(description = "主键") Long id,
    @Schema(description = "所属工作台ID") Long workbenchId,
    @Schema(description = "卡片键,同一工作台内唯一") String cardKey,
    @Schema(description = "卡片名称(展示标题)") String cardName,
    @Schema(description = "卡片类型") String cardType,
    @Schema(description = "宽度档 1/2/3/full") String span,
    @Schema(description = "卡片配置 JSON") String configJson,
    @Schema(description = "排序号") Integer sortNo,
    @Schema(description = "状态 active/disabled") String status,
    @Schema(description = "备注") String remark
) {
}
