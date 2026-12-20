package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

/**
 * 岗位模板里的一项数据范围档位。
 *
 * @param dimensionKey 数据范围维度标识（如 CLASS）
 * @param scopeLevel   档位码（只允许不需要选择节点的档位，如 ALL / RELATED）
 */
@Schema(description = "岗位模板数据范围档位")
public record JobTemplateScopeSave(
    @Schema(description = "数据范围维度标识")
    @NotBlank(message = "数据范围维度不能为空")
    String dimensionKey,
    @Schema(description = "数据范围档位")
    @NotBlank(message = "数据范围档位不能为空")
    String scopeLevel
) {
}
