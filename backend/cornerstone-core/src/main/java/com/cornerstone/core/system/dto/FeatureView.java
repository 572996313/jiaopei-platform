package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "页面功能")
public record FeatureView(
    @Schema(description = "功能ID") Long id,
    @Schema(description = "所属页面菜单ID") Long pageMenuId,
    @Schema(description = "所属页面编码") String pageMenuCode,
    @Schema(description = "所属页面名称") String pageMenuName,
    @Schema(description = "功能业务键(系统生成)") String featureKey,
    @Schema(description = "功能名称") String featureName,
    @Schema(description = "功能说明") String description,
    @Schema(description = "是否敏感操作") Boolean sensitive,
    @Schema(description = "是否内置功能(内置功能不允许删除)") Boolean builtIn,
    @Schema(description = "排序号") Integer sortNo,
    @Schema(description = "状态 active启用/disabled停用") String status,
    @Schema(description = "备注") String remark,
    @Schema(description = "可访问接口") List<FeatureApiView> apis,
    @Schema(description = "更新时间") LocalDateTime updatedAt
) {
}