package com.cornerstone.core.system.feature;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.common.status.CommonStatus;
import com.cornerstone.core.system.domain.SystemFeatureApiEntity;
import com.cornerstone.core.system.domain.SystemFeatureEntity;
import com.cornerstone.core.system.mapper.SystemFeatureApiMapper;
import com.cornerstone.core.system.mapper.SystemFeatureMapper;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * 接口 → 启用功能集合的请求期缓存。
 *
 * <p>按控件方法键缓存，避免每个请求查两次库。通用列表接口所有资源共用同一对 handlerKey，
 * 因此额外按 {@code handlerKey + resourceCode} 缓存，普通接口只看 {@code resource_code=''} 的行。
 * 功能/接口绑定变更后由管理服务主动刷新；多实例部署时各节点下一次访问前仍可能短暂使用
 * 旧快照，与权限快照的会话失效口径一致。</p>
 */
@Component
public class FeaturePermissionCache {

    private final SystemFeatureMapper featureMapper;
    private final SystemFeatureApiMapper featureApiMapper;

    private volatile Map<String, Set<Long>> bindings = Map.of();
    private volatile Map<String, Set<Long>> resourceBindings = Map.of();
    private volatile boolean loaded = false;

    public FeaturePermissionCache(SystemFeatureMapper featureMapper,
                                  SystemFeatureApiMapper featureApiMapper) {
        this.featureMapper = featureMapper;
        this.featureApiMapper = featureApiMapper;
    }

    /** 普通接口绑定的启用功能ID；空集=尚未绑定。 */
    public Set<Long> boundFeatureIds(String handlerKey) {
        ensureLoaded();
        Set<Long> result = bindings.get(handlerKey);
        return result == null ? Set.of() : result;
    }

    /** 通用列表接口按资源绑定的启用功能ID；空集=该资源尚未绑定。 */
    public Set<Long> boundFeatureIds(String handlerKey, String resourceCode) {
        if (resourceCode == null || resourceCode.isBlank()) {
            return boundFeatureIds(handlerKey);
        }
        ensureLoaded();
        Set<Long> result = resourceBindings.get(resourceKey(handlerKey, resourceCode.trim()));
        return result == null ? Set.of() : result;
    }

    public void ensureLoaded() {
        if (loaded) {
            return;
        }
        synchronized (this) {
            if (!loaded) {
                refresh();
            }
        }
    }

    /** 从库重建缓存；管理页保存、功能删除和启动引导完成后调用。 */
    public synchronized void refresh() {
        List<Long> activeFeatureIds = featureMapper.selectList(new LambdaQueryWrapper<SystemFeatureEntity>()
                .eq(SystemFeatureEntity::getStatus, CommonStatus.ACTIVE))
            .stream()
            .map(SystemFeatureEntity::getId)
            .toList();
        Map<String, Set<Long>> next = new HashMap<>();
        Map<String, Set<Long>> nextResources = new HashMap<>();
        if (!activeFeatureIds.isEmpty()) {
            List<SystemFeatureApiEntity> apis = featureApiMapper.selectList(
                new LambdaQueryWrapper<SystemFeatureApiEntity>()
                    .in(SystemFeatureApiEntity::getFeatureId, activeFeatureIds));
            for (SystemFeatureApiEntity api : apis) {
                String resourceCode = api.getResourceCode();
                if (resourceCode == null || resourceCode.isBlank()) {
                    next.computeIfAbsent(api.getHandlerKey(), key -> new HashSet<>())
                        .add(api.getFeatureId());
                } else {
                    nextResources.computeIfAbsent(
                            resourceKey(api.getHandlerKey(), resourceCode.trim()),
                            key -> new HashSet<>())
                        .add(api.getFeatureId());
                }
            }
        }
        bindings = immutable(next);
        resourceBindings = immutable(nextResources);
        loaded = true;
    }

    private static Map<String, Set<Long>> immutable(Map<String, Set<Long>> source) {
        Map<String, Set<Long>> result = new HashMap<>();
        source.forEach((key, value) -> result.put(key, Set.copyOf(value)));
        return Map.copyOf(result);
    }

    private static String resourceKey(String handlerKey, String resourceCode) {
        return handlerKey + "\u0000" + resourceCode;
    }
}
