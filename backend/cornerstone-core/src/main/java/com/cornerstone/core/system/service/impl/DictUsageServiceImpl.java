package com.cornerstone.core.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.system.domain.entity.DataSourceEntity;
import com.cornerstone.core.system.domain.entity.FormConfigEntity;
import com.cornerstone.core.system.domain.entity.ListConfigEntity;
import com.cornerstone.core.system.dto.DictUsageView;
import com.cornerstone.core.system.mapper.DataSourceMapper;
import com.cornerstone.core.system.mapper.FormConfigMapper;
import com.cornerstone.core.system.mapper.ListConfigMapper;
import com.cornerstone.core.system.service.DictUsageService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 字典引用索引实现：逐条解析配置 JSON，按 dictType 精确匹配。
 *
 * <p>与表单使用处扫描（FormConfigServiceImpl#findUsagesByKey）同一口径：不用 LIKE，
 * 避免空白/转义写法不同漏判、前缀相同的编码误判。列表配置的 form_json 仅在
 * dialog_json 没有 formKey 时才算生效，防止旧数据产生幽灵引用。</p>
 */
@Service
public class DictUsageServiceImpl implements DictUsageService {

    private static final Logger log = LoggerFactory.getLogger(DictUsageServiceImpl.class);

    private static final String COMMON_STATUS = "common_status";
    private static final String OPTIONS_LOADER_STATUS = "status";
    private static final String SOURCE_TYPE_DICT = "dict";

    private final ListConfigMapper listConfigMapper;
    private final FormConfigMapper formConfigMapper;
    private final DataSourceMapper dataSourceMapper;
    private final ObjectMapper objectMapper;

    public DictUsageServiceImpl(ListConfigMapper listConfigMapper,
                                FormConfigMapper formConfigMapper,
                                DataSourceMapper dataSourceMapper,
                                ObjectMapper objectMapper) {
        this.listConfigMapper = listConfigMapper;
        this.formConfigMapper = formConfigMapper;
        this.dataSourceMapper = dataSourceMapper;
        this.objectMapper = objectMapper;
    }

    @Override
    public List<DictUsageView> listUsages(String typeCode) {
        String normalized = normalize(typeCode);
        if (normalized == null || normalized.isBlank()) {
            return List.of();
        }
        List<DictUsageView> usages = new ArrayList<>();
        scanListConfigs(normalized, usages);
        scanFormConfigs(normalized, usages);
        scanDataSources(normalized, usages);
        return usages;
    }

    private void scanListConfigs(String typeCode, List<DictUsageView> usages) {
        List<ListConfigEntity> configs = listConfigMapper.selectList(
            new LambdaQueryWrapper<ListConfigEntity>()
                .select(ListConfigEntity::getId, ListConfigEntity::getResourceCode,
                    ListConfigEntity::getResourceName, ListConfigEntity::getMenuCode,
                    ListConfigEntity::getStatus, ListConfigEntity::getColumnsJson,
                    ListConfigEntity::getQueryJson, ListConfigEntity::getFormJson,
                    ListConfigEntity::getDialogJson)
                .orderByAsc(ListConfigEntity::getResourceCode)
                .orderByAsc(ListConfigEntity::getId));
        for (ListConfigEntity config : configs) {
            UsageSource source = new UsageSource(
                "list-column", "列表列", config.getId(), config.getResourceCode(),
                config.getResourceName(), config.getMenuCode(), config.getStatus());
            scanArray(readTreeQuietly(config.getColumnsJson()), typeCode, source, usages);

            UsageSource querySource = new UsageSource(
                "list-query", "列表筛选", config.getId(), config.getResourceCode(),
                config.getResourceName(), config.getMenuCode(), config.getStatus());
            scanArray(readTreeQuietly(config.getQueryJson()), typeCode, querySource, usages);

            // dialog_json.formKey 存在时，运行期读 sys_form_config，旧 form_json 不参与渲染
            if (!hasFormKey(config.getDialogJson())) {
                UsageSource formSource = new UsageSource(
                    "list-form", "列表表单（旧）", config.getId(), config.getResourceCode(),
                    config.getResourceName(), config.getMenuCode(), config.getStatus());
                scanArray(readTreeQuietly(config.getFormJson()), typeCode, formSource, usages);
            }
        }
    }

    private void scanFormConfigs(String typeCode, List<DictUsageView> usages) {
        List<FormConfigEntity> forms = formConfigMapper.selectList(
            new LambdaQueryWrapper<FormConfigEntity>()
                .select(FormConfigEntity::getId, FormConfigEntity::getFormKey,
                    FormConfigEntity::getFormName, FormConfigEntity::getResourceCode,
                    FormConfigEntity::getStatus, FormConfigEntity::getConfigJson)
                .orderByAsc(FormConfigEntity::getFormKey)
                .orderByAsc(FormConfigEntity::getId));
        for (FormConfigEntity form : forms) {
            UsageSource source = new UsageSource(
                "form-field", "通用表单", form.getId(), form.getFormKey(),
                form.getFormName(), null, form.getStatus());
            scanNode(readTreeQuietly(form.getConfigJson()), typeCode, source, usages);
        }
    }

    private void scanDataSources(String typeCode, List<DictUsageView> usages) {
        List<DataSourceEntity> sources = dataSourceMapper.selectList(
            new LambdaQueryWrapper<DataSourceEntity>()
                .select(DataSourceEntity::getId, DataSourceEntity::getSourceCode,
                    DataSourceEntity::getSourceName, DataSourceEntity::getStatus)
                .eq(DataSourceEntity::getSourceType, SOURCE_TYPE_DICT)
                .eq(DataSourceEntity::getDictType, typeCode)
                .orderByAsc(DataSourceEntity::getSourceCode)
                .orderByAsc(DataSourceEntity::getId));
        for (DataSourceEntity source : sources) {
            usages.add(new DictUsageView(
                "data-source", "选项数据源", source.getId(), source.getSourceCode(),
                source.getSourceName(), null, source.getStatus(), "字典来源"));
        }
    }

    /** 列表列/筛选/旧表单都是扁平数组；逐项匹配 dictType，兼容 optionsLoader=status */
    private void scanArray(JsonNode array, String typeCode, UsageSource source, List<DictUsageView> usages) {
        if (array == null || !array.isArray()) {
            return;
        }
        int index = 0;
        for (JsonNode node : array) {
            index++;
            if (node == null || !node.isObject()) {
                continue;
            }
            String label = text(node, "label");
            String field = text(node, "field");
            if (field.isBlank()) {
                field = text(node, "prop");
            }
            String location = label.isBlank() ? "第 " + index + " 项" : label;
            if (!field.isBlank()) {
                location = location + "（" + field + "）";
            }
            if (matchesType(typeCode, node)) {
                addUsage(usages, source, location);
            } else if (matchesStatusOptionLoader(typeCode, node)) {
                addUsage(usages, source, location + "，optionsLoader=status");
            }
        }
    }

    /** 通用表单字段可能嵌套在对象/数组里，递归查找带 dictType 的字段对象 */
    private void scanNode(JsonNode node, String typeCode, UsageSource source, List<DictUsageView> usages) {
        if (node == null) {
            return;
        }
        if (node.isObject()) {
            if (matchesType(typeCode, node)) {
                addUsage(usages, source, fieldLocation(node));
            } else if (matchesStatusOptionLoader(typeCode, node)) {
                addUsage(usages, source, fieldLocation(node) + "，optionsLoader=status");
            }
            Iterator<Map.Entry<String, JsonNode>> children = node.fields();
            while (children.hasNext()) {
                scanNode(children.next().getValue(), typeCode, source, usages);
            }
            return;
        }
        if (node.isArray()) {
            for (JsonNode child : node) {
                scanNode(child, typeCode, source, usages);
            }
        }
    }

    private boolean matchesType(String typeCode, JsonNode node) {
        return typeCode.equals(text(node, "dictType"));
    }

    /**
     * 表单里 optionsLoader=status 读的是宿主的 common_status 状态选项，
     * 属于对 common_status 的间接引用，引用索引里要一并算上。
     */
    private boolean matchesStatusOptionLoader(String typeCode, JsonNode node) {
        return COMMON_STATUS.equals(typeCode)
            && OPTIONS_LOADER_STATUS.equals(text(node, "optionsLoader"));
    }

    private String fieldLocation(JsonNode node) {
        String label = text(node, "label");
        String field = text(node, "field");
        if (!label.isBlank() && !field.isBlank()) {
            return label + "（" + field + "）";
        }
        if (!label.isBlank()) {
            return label;
        }
        return field.isBlank() ? "未命名字段" : field;
    }

    private void addUsage(List<DictUsageView> usages, UsageSource source, String location) {
        usages.add(new DictUsageView(
            source.sourceType(), source.sourceTypeName(), source.configId(), source.sourceCode(),
            source.sourceName(), source.menuCode(), source.status(), location));
    }

    private boolean hasFormKey(String dialogJson) {
        JsonNode dialog = readTreeQuietly(dialogJson);
        return dialog != null && dialog.isObject() && !text(dialog, "formKey").isBlank();
    }

    private JsonNode readTreeQuietly(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readTree(json);
        } catch (JsonProcessingException exception) {
            // 损坏的配置由各自管理页修复；引用索引跳过，不阻断字典页
            log.debug("字典引用索引跳过无法解析的 JSON 配置", exception);
            return null;
        }
    }

    private String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? "" : value.asText("").trim();
    }

    private String normalize(String value) {
        return value == null ? null : value.trim();
    }

    /** 单条来源配置的公共上下文，避免在每个扫描方法里重复传参 */
    private record UsageSource(
        String sourceType,
        String sourceTypeName,
        Long configId,
        String sourceCode,
        String sourceName,
        String menuCode,
        String status
    ) {
    }
}
