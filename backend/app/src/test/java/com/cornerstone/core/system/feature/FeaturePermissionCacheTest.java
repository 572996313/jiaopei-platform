package com.cornerstone.core.system.feature;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.cornerstone.core.system.domain.SystemFeatureApiEntity;
import com.cornerstone.core.system.domain.SystemFeatureEntity;
import com.cornerstone.core.system.mapper.SystemFeatureApiMapper;
import com.cornerstone.core.system.mapper.SystemFeatureMapper;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 功能接口缓存必须把普通接口绑定与通用列表「资源 → 功能」绑定分开：
 * 同一对通用 handlerKey 被多个资源共用，不能因为某个资源绑定就放开其他资源。
 */
class FeaturePermissionCacheTest {

    @Test
    void separatesOrdinaryAndResourceBindings() {
        SystemFeatureMapper featureMapper = mock(SystemFeatureMapper.class);
        SystemFeatureApiMapper apiMapper = mock(SystemFeatureApiMapper.class);
        when(featureMapper.selectList(any())).thenReturn(List.of(feature(1L), feature(2L)));
        when(apiMapper.selectList(any())).thenReturn(List.of(
            api(1L, "com.example.Controller#ordinary()", ""),
            api(1L, GenericListHandlers.PAGE_HANDLER_KEY, "organization-campuses"),
            api(2L, GenericListHandlers.LIST_HANDLER_KEY, "organization-classrooms")));

        FeaturePermissionCache cache = new FeaturePermissionCache(featureMapper, apiMapper);

        assertThat(cache.boundFeatureIds("com.example.Controller#ordinary()"))
            .containsExactly(1L);
        // 通用 handlerKey 本身不进入普通绑定表，避免所有资源被一起放开
        assertThat(cache.boundFeatureIds(GenericListHandlers.PAGE_HANDLER_KEY)).isEmpty();
        assertThat(cache.boundFeatureIds(GenericListHandlers.PAGE_HANDLER_KEY, "organization-campuses"))
            .containsExactly(1L);
        assertThat(cache.boundFeatureIds(GenericListHandlers.LIST_HANDLER_KEY, "organization-classrooms"))
            .containsExactly(2L);
        assertThat(cache.boundFeatureIds(GenericListHandlers.PAGE_HANDLER_KEY, "organization-terms"))
            .isEmpty();
        // 空资源编码回落到普通绑定查询
        assertThat(cache.boundFeatureIds("com.example.Controller#ordinary()", ""))
            .containsExactly(1L);
    }

    private static SystemFeatureEntity feature(Long id) {
        SystemFeatureEntity entity = new SystemFeatureEntity();
        entity.setId(id);
        return entity;
    }

    private static SystemFeatureApiEntity api(Long featureId, String handlerKey, String resourceCode) {
        SystemFeatureApiEntity entity = new SystemFeatureApiEntity();
        entity.setFeatureId(featureId);
        entity.setHandlerKey(handlerKey);
        entity.setResourceCode(resourceCode);
        return entity;
    }
}
