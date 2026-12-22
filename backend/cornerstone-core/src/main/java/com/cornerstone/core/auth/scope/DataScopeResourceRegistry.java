package com.cornerstone.core.auth.scope;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * 数据范围资源注册表：启动期合并各模块的 {@link DataScopeResourceContributor}。
 *
 * <p>启动即校验重复资源键；查不到资源或维度没有执行器时由 {@link DataScopeApplier}
 * 直接报错，失败方向是收紧，不允许「声明了但静默不过滤」。</p>
 */
@Component("dataScopeResourceRegistry")
public class DataScopeResourceRegistry {

    private final Map<String, DataScopeResource> resources;

    public DataScopeResourceRegistry(List<DataScopeResourceContributor> contributors) {
        Map<String, DataScopeResource> merged = new LinkedHashMap<>();
        if (contributors != null) {
            for (DataScopeResourceContributor contributor : contributors) {
                if (contributor == null || contributor.resources() == null) {
                    continue;
                }
                for (DataScopeResource resource : contributor.resources()) {
                    DataScopeResource previous = merged.putIfAbsent(resource.key(), resource);
                    if (previous != null) {
                        throw new IllegalStateException("数据范围资源重复声明：" + resource.key());
                    }
                }
            }
        }
        this.resources = Collections.unmodifiableMap(merged);
    }

    public Optional<DataScopeResource> find(String resourceKey) {
        return Optional.ofNullable(resources.get(resourceKey));
    }

    /** 取资源；未声明直接失败，避免业务侧以为已收窄但实际没有。 */
    public DataScopeResource require(String resourceKey) {
        DataScopeResource resource = resources.get(resourceKey);
        if (resource == null) {
            throw new IllegalStateException("数据范围资源未声明：" + resourceKey);
        }
        return resource;
    }

    public List<DataScopeResource> all() {
        return List.copyOf(resources.values());
    }
}
