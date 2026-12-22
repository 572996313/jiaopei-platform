package com.cornerstone.core.auth.scope;

import com.cornerstone.core.auth.annotation.DataScope;
import com.cornerstone.core.system.feature.FeatureEndpointCatalog;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * 接口数据范围声明目录：扫描控制器上的 {@code @DataScope}，校验资源键已在注册表声明。
 *
 * <p>handlerKey 与 {@code sys_feature_api.handler_key} 完全同口径，权限洞察据此把
 * 「页面 → 页面功能 → 接口 → 资源 → 维度列」串起来；不解析源码、不靠 URL 通配。</p>
 */
@Component("dataScopeEndpointCatalog")
public class DataScopeEndpointCatalog implements SmartInitializingSingleton {

    private final RequestMappingHandlerMapping handlerMapping;
    private final DataScopeResourceRegistry registry;
    private volatile Map<String, DataScopeEndpointDescriptor> cached;

    public DataScopeEndpointCatalog(RequestMappingHandlerMapping handlerMapping,
                                    DataScopeResourceRegistry registry) {
        this.handlerMapping = handlerMapping;
        this.registry = registry;
    }

    @Override
    public void afterSingletonsInstantiated() {
        // 启动期就把非法资源声明暴露出来，避免拖到第一次请求才 500
        snapshot();
    }

    public List<DataScopeEndpointDescriptor> list() {
        return List.copyOf(snapshot().values());
    }

    public Optional<DataScopeEndpointDescriptor> find(String handlerKey) {
        return Optional.ofNullable(snapshot().get(handlerKey));
    }

    private Map<String, DataScopeEndpointDescriptor> snapshot() {
        Map<String, DataScopeEndpointDescriptor> current = cached;
        if (current != null) {
            return current;
        }
        synchronized (this) {
            if (cached == null) {
                cached = scan();
            }
            return cached;
        }
    }

    private Map<String, DataScopeEndpointDescriptor> scan() {
        Map<String, DataScopeEndpointDescriptor> result = new LinkedHashMap<>();
        for (HandlerMethod handlerMethod : handlerMapping.getHandlerMethods().values()) {
            DataScope annotation = AnnotatedElementUtils.findMergedAnnotation(
                handlerMethod.getMethod(), DataScope.class);
            if (annotation == null) {
                annotation = AnnotatedElementUtils.findMergedAnnotation(
                    handlerMethod.getBeanType(), DataScope.class);
            }
            if (annotation == null) {
                continue;
            }
            String handlerKey = FeatureEndpointCatalog.handlerKey(handlerMethod);
            String[] resourceKeys = annotation.resources();
            if (resourceKeys == null || resourceKeys.length == 0) {
                throw new IllegalStateException("接口 @DataScope 未声明资源：" + handlerKey);
            }
            List<DataScopeResource> resources = new ArrayList<>();
            for (String resourceKey : resourceKeys) {
                if (resourceKey == null || resourceKey.isBlank()) {
                    throw new IllegalStateException("接口 @DataScope 资源键为空：" + handlerKey);
                }
                resources.add(registry.find(resourceKey).orElseThrow(() ->
                    new IllegalStateException("接口 @DataScope 引用了未声明的数据范围资源："
                        + resourceKey + "（" + handlerKey + "）")));
            }
            result.put(handlerKey, new DataScopeEndpointDescriptor(
                handlerKey, annotation.mode(), resources));
        }
        return Collections.unmodifiableMap(result);
    }
}
