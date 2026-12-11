package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 字典分类下拉选项。
 * value 是提交给接口的过滤值（未分类为 __uncategorized__），label 是展示文本。
 */
public record DictCategoryView(
    @Schema(description = "分类过滤值", example = "系统通用")
    String value,
    @Schema(description = "分类展示文本", example = "系统通用")
    String label
) {
}
