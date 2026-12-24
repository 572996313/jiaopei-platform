package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "功能可访问接口")
public record FeatureApiView(
    @Schema(description = "接口处理器键") String handlerKey,
    @Schema(description = "HTTP 方法") String httpMethod,
    @Schema(description = "请求路径；接口已不存在时为空") String path,
    @Schema(description = "接口中文说明；接口已不存在时给出提示") String summary,
    @Schema(description = "控制器名称") String controllerName,
    @Schema(description = "接口当前是否仍存在") Boolean exists,
    @Schema(description = "列表资源编码；普通接口为空") String resourceCode,
    @Schema(description = "列表资源名称；普通接口为空") String resourceName
) {

    /** 兼容旧调用方：普通接口没有列表资源维度。 */
    public FeatureApiView(String handlerKey, String httpMethod, String path, String summary,
                          String controllerName, Boolean exists) {
        this(handlerKey, httpMethod, path, summary, controllerName, exists, null, null);
    }
}
