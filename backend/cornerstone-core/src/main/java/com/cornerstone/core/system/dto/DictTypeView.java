package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record DictTypeView(
    @Schema(description = "主键ID")
    Long id,
    @Schema(description = "字典类型编码", example = "room_type")
    String typeCode,
    @Schema(description = "字典类型名称", example = "示例类型")
    String typeName,
    @Schema(description = "字典分类(展示文本,可空;管理页按此过滤)")
    String category,
    @Schema(description = "状态(active=启用,disabled=停用)", allowableValues = {"active", "disabled"})
    String status,
    @Schema(description = "备注")
    String remark,
    @Schema(description = "条目数量")
    long itemCount,
    @Schema(description = "搜索时命中的条目;普通列表为空")
    List<DictItemView> matchedItems
) {
}
