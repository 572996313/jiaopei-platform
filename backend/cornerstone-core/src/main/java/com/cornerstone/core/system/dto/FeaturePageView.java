package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "按页面分组的功能清单")
public record FeaturePageView(
    @Schema(description = "页面菜单ID") Long menuId,
    @Schema(description = "页面编码") String menuCode,
    @Schema(description = "页面名称") String menuName,
    @Schema(description = "前端路由路径") String path,
    @Schema(description = "所属顶层分组ID(与侧边栏一致)") Long groupId,
    @Schema(description = "所属顶层分组名称") String groupName,
    @Schema(description = "页面功能") List<FeatureView> features
) {
}