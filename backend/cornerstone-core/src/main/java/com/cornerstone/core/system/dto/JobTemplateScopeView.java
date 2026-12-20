package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** 岗位模板的数据范围档位展示（维度与档位均已翻译成中文）。 */
@Schema(description = "岗位模板数据范围档位")
public record JobTemplateScopeView(
    @Schema(description = "数据范围维度标识") String dimensionKey,
    @Schema(description = "数据范围维度名称") String dimensionLabel,
    @Schema(description = "数据范围档位码") String scopeLevel,
    @Schema(description = "数据范围档位名称") String scopeLabel
) {
}
