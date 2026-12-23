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
 * 数据范围资源注册表：启动期合并各模块的 {@link DataScopeResourceContributor}，
 * 并叠加页面在数据库里配置的资源（{@link DataScopeResourceOverlayProvider}）。
 *
 * <p>页面配置可以覆盖代码声明的同名资源（按资源键整体替换维度绑定），清除页面配置后自动恢复
 * 代码声明的默认绑定；未配置页面覆盖时以代码声明为准。页面配置按需懒加载（首次使用或保存后刷新），
 * 避免在迁移尚未执行时访问配置表；容器注入时只保存 {@link ObjectProvider}，直到真正读取配置才解析
 * Mapper，防止与 MyBatis 拦截器/SqlSessionFactory 形成构造期循环依赖。
 * 查不到资源或维度没有执行器时由 {@link DataScopeApplier} 直接报错，不允许「声明了但静默不过滤」。</p>
 */
@Component("dataScopeResourceRegistry")
public class DataScopeResourceRegistry {

    private final Map<String, DataScopeResource> codeResources;
    private final DataScopeResourceOverlayProvider overlayProvider;
    private final ObjectProvider<DataScopeResourceOverlayProvider> overlayProviderSource;
    private volatile Map<String, DataScopeResource> resources;

    public DataScopeResourceRegistry(List<DataScopeResourceContributor> contributors) {
        this(contributors, (DataScopeResourceOverlayProvider) null, null);
    }

    @Autowired
    public DataScopeResourceRegistry(List<DataScopeResourceContributor> contributors,
                                     ObjectProvider<DataScopeResourceOverlayProvider> overlayProviders) {
        this(contributors, null, overlayProviders);
    }

    public DataScopeResourceRegistry(List<DataScopeResourceContributor> contributors,
                                     DataScopeResourceOverlayProvider overlayProvider) {
        this(contributors, overlayProvider, null);
    }

    private DataScopeResourceRegistry(List<DataScopeResourceContributor> contributors,
                                      DataScopeResourceOverlayProvider overlayProvider,
                                      ObjectProvider<DataScopeResourceOverlayProvider> overlayProviderSource) {
        this.codeResources = Collections.unmodifiableMap(mergeCodeResources(contributors));
        this.overlayProvider = overlayProvider;
        this.overlayProviderSource = overlayProviderSource;
        // 无页面配置来源（单测/切片）时无需懒加载；有来源时等首次使用再读库
        this.resources = overlayProvider == null && overlayProviderSource == null ? codeResources : null;
    }

    public Optional<DataScopeResource> find(String resourceKey) {
        return Optional.ofNullable(current().get(resourceKey));
    }

    /** 取资源；未声明直接失败，避免业务侧以为已收窄但实际没有。 */
    public DataScopeResource require(String resourceKey) {
        DataScopeResource resource = current().get(resourceKey);
        if (resource == null) {
            throw new IllegalStateException("数据范围资源未声明：" + resourceKey);
        }
        return resource;
    }

    public List<DataScopeResource> all() {
        return List.copyOf(current().values());
    }

    /** 该资源键是否已由代码声明（页面配置可覆盖，清除后恢复代码默认）。 */
    public boolean isCodeDeclared(String resourceKey) {
        return codeResources.containsKey(resourceKey);
    }

    /** 代码声明的原始资源（不含页面覆盖），供配置页面展示默认绑定。 */
    public Optional<DataScopeResource> findCode(String resourceKey) {
        return Optional.ofNullable(codeResources.get(resourceKey));
    }

    /** 全部代码声明资源（不含页面覆盖）。 */
    public List<DataScopeResource> allCode() {
        return List.copyOf(codeResources.values());
    }

    /** 重新读取页面配置并重建快照；配置保存/清除后调用。 */
    public synchronized void refresh() {
        Map<String, DataScopeResource> merged = new LinkedHashMap<>(codeResources);
        DataScopeResourceOverlayProvider provider = resolveOverlayProvider();
        if (provider != null) {
            List<DataScopeResource> configured = provider.loadConfigured();
            if (configured != null) {
                java.util.Set<String> configuredKeys = new java.util.HashSet<>();
                for (DataScopeResource resource : configured) {
                    if (resource == null) {
                        continue;
                    }
                    if (!configuredKeys.add(resource.key())) {
                        throw new IllegalStateException("数据范围资源重复声明：" + resource.key());
                    }
                    // 页面配置覆盖代码声明的同名资源；清除后下一次 refresh 自动回落到代码默认
                    merged.put(resource.key(), resource);
                }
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

    private static Map<String, DataScopeResource> mergeCodeResources(
        List<DataScopeResourceContributor> contributors) {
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
        return merged;
    }
}
