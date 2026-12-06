package com.cornerstone.core.system.dto;

import com.cornerstone.core.auth.scope.RoleDataScopeLevel;
import com.cornerstone.core.auth.scope.RoleDataScopeOption;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * 角色授权弹窗里的一个数据范围维度。
 *
 * @param levels    该维度开放的档位，按界面展示顺序
 * @param configured false=没有任何授权行，等同最宽的「企业级」，用于界面提示存量角色
 * @param values    自定义档的白名单；其余档位为空
 * @param options   当前机构下可选的节点（含停用项，便于移除）
 */
@Schema(description = "角色数据范围")
public record RoleDataScopeView(
    @Schema(description = "数据范围维度标识") String dimensionKey,
    @Schema(description = "维度中文名") String dimensionLabel,
    @Schema(description = "该维度开放的档位") List<RoleDataScopeLevel> levels,
    @Schema(description = "当前档位；未配置时为企业级") String scopeLevel,
    @Schema(description = "是否已经显式配置过") Boolean configured,
    @Schema(description = "自定义档的节点ID列表") List<Long> values,
    @Schema(description = "可选节点") List<RoleDataScopeOption> options
) {
}
