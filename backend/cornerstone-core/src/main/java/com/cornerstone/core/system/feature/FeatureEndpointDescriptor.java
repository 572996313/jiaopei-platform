package com.cornerstone.core.system.feature;

import java.util.List;

/**
 * 运行时接口目录中的一项。{@code handlerKey} 按控制器方法而不是 URL 生成，
 * 因此同一个接口换个路径不影响已绑定的功能。
 *
 * @param featureKeys         接口声明的页面功能键（@FeatureApi）；未声明时为空列表
 * @param legacyPermissionCodes 过渡期旧注解（@RequiresPermission）上的权限码；迁移完成后随注解一起移除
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
    List<String> featureKeys,
    List<String> legacyPermissionCodes
) {
}
