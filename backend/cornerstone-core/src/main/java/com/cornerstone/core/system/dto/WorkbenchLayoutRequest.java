package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "用户工作台布局保存请求")
public record WorkbenchLayoutRequest(
    @Schema(description = "布局 JSON(order 卡片键顺序数组, hidden 隐藏卡片键数组)") String layoutJson
) {
}
