package com.cornerstone.core.system.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.cornerstone.core.system.domain.entity.DataSourceEntity;
import com.cornerstone.core.system.domain.entity.FormConfigEntity;
import com.cornerstone.core.system.domain.entity.ListConfigEntity;
import com.cornerstone.core.system.dto.DictUsageView;
import com.cornerstone.core.system.mapper.DataSourceMapper;
import com.cornerstone.core.system.mapper.FormConfigMapper;
import com.cornerstone.core.system.mapper.ListConfigMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DictUsageServiceImplTest {

    @Mock
    private ListConfigMapper listConfigMapper;

    @Mock
    private FormConfigMapper formConfigMapper;

    @Mock
    private DataSourceMapper dataSourceMapper;

    /** LambdaQueryWrapper 的字段引用需要实体元数据；纯 Mockito 单测里手动注册一次 */
    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, ListConfigEntity.class);
        TableInfoHelper.initTableInfo(assistant, FormConfigEntity.class);
        TableInfoHelper.initTableInfo(assistant, DataSourceEntity.class);
    }

    private DictUsageServiceImpl service() {
        return new DictUsageServiceImpl(listConfigMapper, formConfigMapper, dataSourceMapper, new ObjectMapper());
    }

    @Test
    void listUsagesCollectsListFormAndDataSourceReferences() {
        ListConfigEntity config = new ListConfigEntity();
        config.setId(2L);
        config.setResourceCode("system-roles");
        config.setResourceName("角色管理");
        config.setMenuCode("system_roles");
        config.setStatus("active");
        config.setColumnsJson("[{\"prop\":\"status\",\"label\":\"状态\",\"type\":\"dict\","
            + "\"dictType\":\"common_status\"}]");
        config.setQueryJson("[{\"field\":\"status\",\"label\":\"状态\",\"type\":\"dict-select\","
            + "\"dictType\":\"common_status\"}]");
        // 没有 formKey：旧 form_json 生效，optionsLoader=status 也算 common_status 引用
        config.setDialogJson("{\"width\":\"640px\"}");
        config.setFormJson("[{\"field\":\"status\",\"label\":\"状态\",\"type\":\"select\","
            + "\"optionsLoader\":\"status\"}]");

        FormConfigEntity form = new FormConfigEntity();
        form.setId(30L);
        form.setFormKey("system-roles:dialog");
        form.setFormName("角色弹窗");
        form.setStatus("active");
        form.setConfigJson("{\"fields\":[{\"field\":\"status\",\"label\":\"状态\","
            + "\"type\":\"dict-select\",\"dictType\":\"common_status\"}]}");

        DataSourceEntity source = new DataSourceEntity();
        source.setId(8L);
        source.setSourceCode("status-options");
        source.setSourceName("状态选项");
        source.setSourceType("dict");
        source.setDictType("common_status");
        source.setStatus("active");

        when(listConfigMapper.selectList(any())).thenReturn(List.of(config));
        when(formConfigMapper.selectList(any())).thenReturn(List.of(form));
        when(dataSourceMapper.selectList(any())).thenReturn(List.of(source));

        List<DictUsageView> usages = service().listUsages("common_status");

        assertEquals(5, usages.size());
        assertTrue(usages.stream().anyMatch(usage -> "列表列".equals(usage.sourceTypeName())));
        assertTrue(usages.stream().anyMatch(usage -> "列表表单（旧）".equals(usage.sourceTypeName())));
        assertTrue(usages.stream().anyMatch(usage -> "通用表单".equals(usage.sourceTypeName())));
        assertTrue(usages.stream().anyMatch(usage -> "选项数据源".equals(usage.sourceTypeName())));
    }

    @Test
    void listUsagesIgnoresLegacyFormJsonWhenDialogHasFormKey() {
        ListConfigEntity config = new ListConfigEntity();
        config.setId(2L);
        config.setResourceCode("system-roles");
        config.setResourceName("角色管理");
        config.setStatus("active");
        config.setColumnsJson("[]");
        config.setQueryJson("[]");
        config.setDialogJson("{\"formKey\":\"system-roles:dialog\"}");
        config.setFormJson("[{\"field\":\"status\",\"label\":\"状态\",\"type\":\"select\","
            + "\"optionsLoader\":\"status\"}]");

        when(listConfigMapper.selectList(any())).thenReturn(List.of(config));
        when(formConfigMapper.selectList(any())).thenReturn(List.of());
        when(dataSourceMapper.selectList(any())).thenReturn(List.of());

        List<DictUsageView> usages = service().listUsages("common_status");

        assertTrue(usages.isEmpty());
    }

    @Test
    void listUsagesReturnsEmptyForBlankTypeCode() {
        assertTrue(service().listUsages(" ").isEmpty());
    }
}
