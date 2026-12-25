package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "动作目录缺口：代码登记的动作在数据库里找不到所属页面")
public record ActionCatalogGapView(
    @Schema(description = "动作业务键") String actionKey,
    @Schema(description = "所属页面编码") String pageMenuCode,
    @Schema(description = "缺口说明") String message
) {
}
