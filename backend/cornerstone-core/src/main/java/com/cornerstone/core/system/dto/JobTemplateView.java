package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** 岗位模板详情：页面、功能与数据范围的组合。 */
@Schema(description = "岗位模板")
public record JobTemplateView(
    @Schema(description = "模板ID") Long id,
    @Schema(description = "模板编码") String templateCode,
    @Schema(description = "模板名称") String templateName,
    @Schema(description = "模板说明") String description,
    @Schema(description = "是否内置模板") Boolean builtIn,
    @Schema(description = "排序号") Integer sortNo,
    @Schema(description = "状态") String status,
    @Schema(description = "备注") String remark,
    @Schema(description = "模板包含的页面/菜单节点ID") List<Long> menuIds,
    @Schema(description = "模板包含的页面功能ID") List<Long> featureIds,
    @Schema(description = "模板包含的数据范围档位") List<JobTemplateScopeView> scopes
) {
}
