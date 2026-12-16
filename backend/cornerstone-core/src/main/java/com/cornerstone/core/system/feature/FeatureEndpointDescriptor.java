package com.cornerstone.core.system.feature;

/**
 * 运行时接口目录中的一项。{@code handlerKey} 按控制器方法而不是 URL 生成，
 * 因此同一个接口换个路径不影响已绑定的功能。
 *
 * @param legacyPermissionCode 过渡期旧注解上的权限码；没有 @RequiresPermission 时为空
 */
public record FeatureEndpointDescriptor(
    String handlerKey,
    String httpMethod,
    String path,
    String summary,
    String controllerName,
    String controllerClass,
    String moduleLabel,
    boolean write,
    String legacyPermissionCode
) {
}