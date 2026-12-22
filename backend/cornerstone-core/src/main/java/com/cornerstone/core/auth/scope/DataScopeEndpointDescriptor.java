package com.cornerstone.core.auth.scope;

import java.util.List;

/**
 * 一个带 {@code @DataScope} 声明的接口及其解析后的资源定义。
 *
 * @param handlerKey 控制器方法稳定键（与 {@code sys_feature_api.handler_key} 同口径）
 * @param mode       接口声明的执行模式
 * @param resources  接口涉及的资源定义（已通过资源注册表校验）
 */
public record DataScopeEndpointDescriptor(
    String handlerKey,
    DataScopeMode mode,
    List<DataScopeResource> resources
) {

    public DataScopeEndpointDescriptor {
        resources = resources == null ? List.of() : List.copyOf(resources);
    }
}
