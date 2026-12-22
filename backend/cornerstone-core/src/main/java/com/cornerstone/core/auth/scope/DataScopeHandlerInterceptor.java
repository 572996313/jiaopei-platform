package com.cornerstone.core.auth.scope;

import com.cornerstone.core.system.feature.FeatureEndpointCatalog;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.LinkedHashSet;
import java.util.Set;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 把当前请求命中的 {@code @DataScope} 声明写入 {@link DataScopeContextHolder}。
 *
 * <p>只做上下文绑定，不直接改 SQL；真正执行由 MyBatis 拦截器根据
 * {@code cornerstone.data-scope.mode}（off / shadow / enforce）决定。</p>
 */
@Component("dataScopeHandlerInterceptor")
public class DataScopeHandlerInterceptor implements HandlerInterceptor {

    private final ObjectProvider<DataScopeEndpointCatalog> endpointCatalogProvider;

    public DataScopeHandlerInterceptor(ObjectProvider<DataScopeEndpointCatalog> endpointCatalogProvider) {
        this.endpointCatalogProvider = endpointCatalogProvider;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }
        // WebMvc 切片测试只装配拦截器、不装配接口目录，此时保持无上下文（不改写 SQL）
        DataScopeEndpointCatalog endpointCatalog = endpointCatalogProvider.getIfAvailable();
        if (endpointCatalog == null) {
            return true;
        }
        String handlerKey = FeatureEndpointCatalog.handlerKey(handlerMethod);
        endpointCatalog.find(handlerKey).ifPresent(descriptor -> {
            Set<String> resources = new LinkedHashSet<>();
            descriptor.resources().forEach(resource -> resources.add(resource.key()));
            DataScopeContextHolder.set(
                new DataScopeRequestContext(handlerKey, resources, descriptor.mode()));
        });
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        DataScopeContextHolder.clear();
    }
}
