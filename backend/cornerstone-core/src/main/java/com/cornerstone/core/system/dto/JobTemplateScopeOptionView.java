package com.cornerstone.core.system.dto;

import com.cornerstone.core.auth.scope.RoleDataScopeLevel;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** 岗位模板编辑器里某个维度可选的档位（只返回不需要选择节点的档位）。 */
@Schema(description = "岗位模板数据范围可选项")
public record JobTemplateScopeOptionView(
    @Schema(description = "数据范围维度标识") String dimensionKey,
    @Schema(description = "数据范围维度名称") String dimensionLabel,
    @Schema(description = "可选档位") List<RoleDataScopeLevel> levels
) {
}
