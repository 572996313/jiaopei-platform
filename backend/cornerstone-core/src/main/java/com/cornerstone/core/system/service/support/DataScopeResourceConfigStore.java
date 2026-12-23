package com.cornerstone.core.system.service.support;

import com.cornerstone.core.auth.scope.DataScopeBinding;
import com.cornerstone.core.auth.scope.DataScopeColumnMode;
import com.cornerstone.core.auth.scope.DataScopeResource;
import com.cornerstone.core.auth.scope.DataScopeResourceOverlayProvider;
import com.cornerstone.core.system.domain.entity.DataScopeResourceBindingEntity;
import com.cornerstone.core.system.domain.entity.DataScopeResourceEntity;
import com.cornerstone.core.system.mapper.DataScopeResourceBindingMapper;
import com.cornerstone.core.system.mapper.DataScopeResourceMapper;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * 页面配置数据范围资源的读取：资源表 + 维度绑定表 → {@link DataScopeResource}。
 *
 * <p>只做读取与组装，不做校验降级：行内容不合法（缺绑定、模式不识别、非哨兵模式带哨兵值）
 * 时由记录构造器直接抛错，避免「配了但静默不过滤」。</p>
 */
@Component("dataScopeResourceConfigStore")
public class DataScopeResourceConfigStore implements DataScopeResourceOverlayProvider {

    private final DataScopeResourceMapper resourceMapper;
    private final DataScopeResourceBindingMapper bindingMapper;

    public DataScopeResourceConfigStore(DataScopeResourceMapper resourceMapper,
                                        DataScopeResourceBindingMapper bindingMapper) {
        this.resourceMapper = resourceMapper;
        this.bindingMapper = bindingMapper;
    }

    @Override
    public List<DataScopeResource> loadConfigured() {
        List<DataScopeResourceEntity> resources = resourceMapper.selectList(null);
        if (resources == null || resources.isEmpty()) {
            return List.of();
        }
        List<DataScopeResourceBindingEntity> bindings = bindingMapper.selectList(null);
        Map<Long, List<DataScopeResourceBindingEntity>> byResource = new LinkedHashMap<>();
        if (bindings != null) {
            for (DataScopeResourceBindingEntity binding : bindings) {
                byResource.computeIfAbsent(binding.getResourceId(), key -> new ArrayList<>())
                    .add(binding);
            }
        }
        List<DataScopeResource> result = new ArrayList<>();
        for (DataScopeResourceEntity entity : resources) {
            if (entity == null) {
                continue;
            }
            List<DataScopeBinding> resourceBindings = new ArrayList<>();
            for (DataScopeResourceBindingEntity binding
                : byResource.getOrDefault(entity.getId(), List.of())) {
                DataScopeColumnMode mode;
                try {
                    mode = DataScopeColumnMode.valueOf(binding.getMode());
                } catch (IllegalArgumentException ex) {
                    throw new IllegalStateException("数据范围资源配置的收窄方式不合法："
                        + binding.getMode() + "（资源 " + entity.getResourceKey() + "）");
                }
                resourceBindings.add(new DataScopeBinding(
                    binding.getDimensionKey(),
                    binding.getColumnName(),
                    mode,
                    binding.getSentinelValue() == null ? 0L : binding.getSentinelValue()));
            }
            result.add(new DataScopeResource(
                entity.getResourceKey(), entity.getLabel(), resourceBindings));
        }
        return result;
    }
}
