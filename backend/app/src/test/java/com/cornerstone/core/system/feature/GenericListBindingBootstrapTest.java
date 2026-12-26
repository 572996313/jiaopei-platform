package com.cornerstone.core.system.feature;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.cornerstone.core.system.domain.SystemFeatureApiEntity;
import com.cornerstone.core.system.domain.SystemFeatureEntity;
import com.cornerstone.core.system.domain.SystemMenuEntity;
import com.cornerstone.core.system.domain.entity.ListConfigEntity;
import com.cornerstone.core.system.mapper.ListConfigMapper;
import com.cornerstone.core.system.mapper.SystemFeatureApiMapper;
import com.cornerstone.core.system.mapper.SystemFeatureMapper;
import com.cornerstone.core.system.mapper.SystemMenuMapper;
import java.util.List;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 通用列表资源绑定引导：按 menu_code 对应页面功能初始化绑定，
 * 且资源已有绑定时不再自动补绑（管理员解绑/调整结果不能被重启复活）。
 */
class GenericListBindingBootstrapTest {

    @BeforeAll
    static void initTableInfo() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, ""),
            ListConfigEntity.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, ""),
            SystemMenuEntity.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, ""),
            SystemFeatureEntity.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, ""),
            SystemFeatureApiEntity.class);
    }

    @Test
    void bindsPageFeaturesWhenResourceHasNoBinding() {
        ListConfigMapper listConfigMapper = mock(ListConfigMapper.class);
        SystemMenuMapper menuMapper = mock(SystemMenuMapper.class);
        SystemFeatureMapper featureMapper = mock(SystemFeatureMapper.class);
        SystemFeatureApiMapper apiMapper = mock(SystemFeatureApiMapper.class);
        when(listConfigMapper.selectList(any())).thenReturn(List.of(config("organization-campuses",
            "organization_campus")));
        when(menuMapper.selectList(any())).thenReturn(List.of(menu(10L, "organization_campus")));
        when(featureMapper.selectList(any())).thenReturn(List.of(
            feature(1L, 10L), feature(2L, 10L), feature(3L, 20L)));
        when(apiMapper.selectCount(any())).thenReturn(0L);

        newBootstrap(listConfigMapper, menuMapper, featureMapper, apiMapper, mock(FeaturePermissionCache.class))
            .run(null);

        ArgumentCaptor<SystemFeatureApiEntity> captor = ArgumentCaptor.forClass(SystemFeatureApiEntity.class);
        verify(apiMapper, times(4)).insert(captor.capture());
        List<SystemFeatureApiEntity> inserted = captor.getAllValues();
        assertThat(inserted).allMatch(api -> "organization-campuses".equals(api.getResourceCode()));
        assertThat(inserted).extracting(SystemFeatureApiEntity::getFeatureId)
            .containsOnly(1L, 2L);
        assertThat(inserted).extracting(SystemFeatureApiEntity::getHandlerKey)
            .containsOnly(GenericListHandlers.PAGE_HANDLER_KEY, GenericListHandlers.LIST_HANDLER_KEY);
    }

    @Test
    void skipsResourceThatAlreadyHasBinding() {
        ListConfigMapper listConfigMapper = mock(ListConfigMapper.class);
        SystemMenuMapper menuMapper = mock(SystemMenuMapper.class);
        SystemFeatureMapper featureMapper = mock(SystemFeatureMapper.class);
        SystemFeatureApiMapper apiMapper = mock(SystemFeatureApiMapper.class);
        FeaturePermissionCache permissionCache = mock(FeaturePermissionCache.class);
        when(listConfigMapper.selectList(any())).thenReturn(List.of(config("organization-campuses",
            "organization_campus")));
        when(menuMapper.selectList(any())).thenReturn(List.of(menu(10L, "organization_campus")));
        when(featureMapper.selectList(any())).thenReturn(List.of(feature(1L, 10L)));
        // 资源下已有一条绑定（可能是管理员保留或手工调整后的结果）
        when(apiMapper.selectCount(any())).thenReturn(1L);

        newBootstrap(listConfigMapper, menuMapper, featureMapper, apiMapper, permissionCache).run(null);

        verify(apiMapper, never()).insert(any(SystemFeatureApiEntity.class));
        verify(permissionCache, never()).refresh();
    }

    @Test
    void skipsConfigWhoseMenuHasNoFeature() {
        ListConfigMapper listConfigMapper = mock(ListConfigMapper.class);
        SystemMenuMapper menuMapper = mock(SystemMenuMapper.class);
        SystemFeatureMapper featureMapper = mock(SystemFeatureMapper.class);
        SystemFeatureApiMapper apiMapper = mock(SystemFeatureApiMapper.class);
        when(listConfigMapper.selectList(any())).thenReturn(List.of(config("organization-campuses",
            "organization_campus")));
        when(menuMapper.selectList(any())).thenReturn(List.of(menu(10L, "organization_campus")));
        when(featureMapper.selectList(any())).thenReturn(List.of(feature(1L, 20L)));
        when(apiMapper.selectCount(any())).thenReturn(0L);

        newBootstrap(listConfigMapper, menuMapper, featureMapper, apiMapper, mock(FeaturePermissionCache.class))
            .run(null);

        verify(apiMapper, never()).insert(any(SystemFeatureApiEntity.class));
    }

    @SuppressWarnings("unchecked")
    private static GenericListBindingBootstrap newBootstrap(ListConfigMapper listConfigMapper,
                                                            SystemMenuMapper menuMapper,
                                                            SystemFeatureMapper featureMapper,
                                                            SystemFeatureApiMapper apiMapper,
                                                            FeaturePermissionCache permissionCache) {
        TransactionTemplate transactionTemplate = mock(TransactionTemplate.class);
        when(transactionTemplate.execute(any(TransactionCallback.class))).thenAnswer(invocation ->
            ((TransactionCallback<Object>) invocation.getArgument(0)).doInTransaction(null));
        return new GenericListBindingBootstrap(listConfigMapper, menuMapper, featureMapper,
            apiMapper, permissionCache, transactionTemplate);
    }

    private static ListConfigEntity config(String resourceCode, String menuCode) {
        ListConfigEntity entity = new ListConfigEntity();
        entity.setResourceCode(resourceCode);
        entity.setMenuCode(menuCode);
        entity.setQueryTable("jp_campus");
        entity.setStatus("active");
        return entity;
    }

    private static SystemMenuEntity menu(Long id, String menuCode) {
        SystemMenuEntity entity = new SystemMenuEntity();
        entity.setId(id);
        entity.setMenuCode(menuCode);
        entity.setMenuType("menu");
        entity.setPortal("admin");
        return entity;
    }

    private static SystemFeatureEntity feature(Long id, Long pageMenuId) {
        SystemFeatureEntity entity = new SystemFeatureEntity();
        entity.setId(id);
        entity.setPageMenuId(pageMenuId);
        return entity;
    }
}
