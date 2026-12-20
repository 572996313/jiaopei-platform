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
 * <p>按控件方法键缓存，避免每个请求查两次库。功能/接口绑定变更后由管理服务主动刷新；
 * 多实例部署时各节点下一次访问前仍可能短暂使用旧快照，与权限快照的会话失效口径一致。</p>
 */
@Component
public class FeaturePermissionCache {

    private final SystemFeatureMapper featureMapper;
    private final SystemFeatureApiMapper featureApiMapper;

    private volatile Map<String, Set<Long>> bindings = Map.of();
    private volatile boolean loaded = false;

    public FeaturePermissionCache(SystemFeatureMapper featureMapper,
                                  SystemFeatureApiMapper featureApiMapper) {
        this.featureMapper = featureMapper;
        this.featureApiMapper = featureApiMapper;
    }

    /** 接口绑定的启用功能ID；空集=尚未绑定。 */
    public Set<Long> boundFeatureIds(String handlerKey) {
        ensureLoaded();
        Set<Long> result = bindings.get(handlerKey);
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
        if (!activeFeatureIds.isEmpty()) {
            List<SystemFeatureApiEntity> apis = featureApiMapper.selectList(
                new LambdaQueryWrapper<SystemFeatureApiEntity>()
                    .in(SystemFeatureApiEntity::getFeatureId, activeFeatureIds));
            for (SystemFeatureApiEntity api : apis) {
                next.computeIfAbsent(api.getHandlerKey(), key -> new HashSet<>())
                    .add(api.getFeatureId());
            }
        }
        Map<String, Set<Long>> immutable = new HashMap<>();
        next.forEach((key, value) -> immutable.put(key, Set.copyOf(value)));
        bindings = Map.copyOf(immutable);
        loaded = true;
    }
}