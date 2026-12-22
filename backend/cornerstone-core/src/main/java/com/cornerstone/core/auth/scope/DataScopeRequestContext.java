package com.cornerstone.core.auth.scope;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 当前请求命中的 {@code @DataScope} 接口上下文，由 MVC 拦截器写入、请求结束清理。
 *
 * @param handlerKey 当前控制器方法稳定键
 * @param resources  接口声明的资源键集合
 * @param mode       接口声明的执行模式
 */
public record DataScopeRequestContext(
    String handlerKey,
    Set<String> resources,
    DataScopeMode mode
) {

    public DataScopeRequestContext {
        resources = resources == null ? Set.of() : Set.copyOf(new LinkedHashSet<>(resources));
    }
}
