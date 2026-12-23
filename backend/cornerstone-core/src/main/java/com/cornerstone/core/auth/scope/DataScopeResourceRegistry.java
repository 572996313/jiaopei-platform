package com.cornerstone.core.auth.scope;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * 数据范围资源注册表：资源声明统一来自「数据范围配置」页面写入的数据库配置
 * （{@link DataScopeResourceOverlayProvider}）。
 *
 * <p>配置按需懒加载（首次使用或保存/清除事务提交后刷新），避免在迁移尚未执行时访问配置表；
 * 容器注入时只保存 {@link ObjectProvider}，直到真正读取配置才解析 Mapper，
 * 防止与 MyBatis 拦截器/SqlSessionFactory 形成构造期循环依赖。
 * 单测可通过构造器直接注入固定资源，不访问数据库。
 * 查不到资源或维度没有执行器时由 {@link DataScopeApplier} 直接报错，不允许「配置缺失却静默不过滤」。</p>
 */
@Component("dataScopeResourceRegistry")
public class DataScopeResourceRegistry {

    private final Map<String, DataScopeResource> fixedResources;
    private final DataScopeResourceOverlayProvider overlayProvider;
    private final ObjectProvider<DataScopeResourceOverlayProvider> overlayProviderSource;
    private volatile Map<String, DataScopeResource> resources;

    /** 单测用：直接注入固定资源，不访问数据库。 */
    public DataScopeResourceRegistry(List<DataScopeResource> fixedResources) {
        this(fixedResources, null, null);
    }

    /** 单测用：固定资源叠加配置来源，便于验证刷新行为。 */
    public DataScopeResourceRegistry(List<DataScopeResource> fixedResources,
                                     DataScopeResourceOverlayProvider overlayProvider) {
        this(fixedResources, overlayProvider, null);
    }

    @Autowired
    public DataScopeResourceRegistry(ObjectProvider<DataScopeResourceOverlayProvider> overlayProviders) {
        this(List.of(), null, overlayProviders);
    }

    private DataScopeResourceRegistry(List<DataScopeResource> fixedResources,
                                      DataScopeResourceOverlayProvider overlayProvider,
                                      ObjectProvider<DataScopeResourceOverlayProvider> overlayProviderSource) {
        this.fixedResources = Collections.unmodifiableMap(indexResources(fixedResources));
        this.overlayProvider = overlayProvider;
        this.overlayProviderSource = overlayProviderSource;
        // 无配置来源（单测/切片）时直接使用固定资源；有来源时等首次使用再读库
        this.resources = overlayProvider == null && overlayProviderSource == null ? this.fixedResources : null;
    }

    public Optional<DataScopeResource> find(String resourceKey) {
        return Optional.ofNullable(current().get(resourceKey));
    }

    /** 取资源；未配置直接失败，避免业务侧以为已收窄但实际没有。 */
    public DataScopeResource require(String resourceKey) {
        DataScopeResource resource = current().get(resourceKey);
        if (resource == null) {
            throw new IllegalStateException("数据范围资源未配置：" + resourceKey);
        }
        return resource;
    }

    public List<DataScopeResource> all() {
        return List.copyOf(current().values());
    }

    /** 重新读取数据库配置并重建快照；配置保存/清除后调用。 */
    public synchronized void refresh() {
        Map<String, DataScopeResource> merged = new LinkedHashMap<>(fixedResources);
        DataScopeResourceOverlayProvider provider = resolveOverlayProvider();
        if (provider != null) {
            List<DataScopeResource> configured = provider.loadConfigured();
            if (configured != null) {
                Map<String, DataScopeResource> loaded = new LinkedHashMap<>();
                for (DataScopeResource resource : configured) {
                    if (resource == null) {
                        continue;
                    }
                    if (loaded.putIfAbsent(resource.key(), resource) != null) {
                        throw new IllegalStateException("数据范围资源重复配置：" + resource.key());
                    }
                }
                merged.putAll(loaded);
            }
        }
        this.resources = Collections.unmodifiableMap(merged);
    }

    private DataScopeResourceOverlayProvider resolveOverlayProvider() {
        if (overlayProvider != null) {
            return overlayProvider;
        }
        return overlayProviderSource == null ? null : overlayProviderSource.getIfAvailable();
    }

    private Map<String, DataScopeResource> current() {
        Map<String, DataScopeResource> snapshot = resources;
        if (snapshot == null) {
            synchronized (this) {
                snapshot = resources;
                if (snapshot == null) {
                    refresh();
                    snapshot = resources;
                }
            }
        }
        return snapshot;
    }

    private static Map<String, DataScopeResource> indexResources(List<DataScopeResource> resources) {
        Map<String, DataScopeResource> merged = new LinkedHashMap<>();
        if (resources != null) {
            for (DataScopeResource resource : resources) {
                if (resource == null) {
                    continue;
                }
                DataScopeResource previous = merged.putIfAbsent(resource.key(), resource);
                if (previous != null) {
                    throw new IllegalStateException("数据范围资源重复声明：" + resource.key());
                }
            }
        }
        return merged;
    }
}
