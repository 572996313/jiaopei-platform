package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "可绑定到页面功能的通用列表资源")
public record FeatureListResourceView(
    @Schema(description = "列表资源编码(sys_list_config.resource_code)") String resourceCode,
    @Schema(description = "列表资源名称") String resourceName,
    @Schema(description = "关联菜单编码") String menuCode,
    @Schema(description = "查询接口路径") String endpoint,
    @Schema(description = "通用查询物理表名") String queryTable,
    @Schema(description = "已绑定该资源的启用功能名称") List<String> boundFeatureNames
) {
}
