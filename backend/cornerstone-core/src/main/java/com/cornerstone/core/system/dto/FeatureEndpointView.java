package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "接口选择器中的一项")
public record FeatureEndpointView(
    @Schema(description = "接口处理器键") String handlerKey,
    @Schema(description = "HTTP 方法") String httpMethod,
    @Schema(description = "请求路径") String path,
    @Schema(description = "接口中文说明") String summary,
    @Schema(description = "控制器名称") String controllerName,
    @Schema(description = "模块名称") String moduleLabel,
    @Schema(description = "是否写接口") Boolean write,
    @Schema(description = "已绑定该接口的功能名称(仅启用功能)") List<String> boundFeatureNames
) {
}