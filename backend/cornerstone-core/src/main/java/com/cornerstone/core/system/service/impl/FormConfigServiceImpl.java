package com.cornerstone.core.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.status.CommonStatus;
import com.cornerstone.core.system.domain.entity.FormConfigEntity;
import com.cornerstone.core.system.domain.entity.ListConfigEntity;
import com.cornerstone.core.system.dto.FormConfigCreateRequest;
import com.cornerstone.core.system.dto.FormConfigDefinitionView;
import com.cornerstone.core.system.dto.FormConfigOptionView;
import com.cornerstone.core.system.dto.FormConfigStatusRequest;
import com.cornerstone.core.system.dto.FormConfigUpdateRequest;
import com.cornerstone.core.system.dto.FormConfigUsageView;
import com.cornerstone.core.system.dto.FormConfigView;
import com.cornerstone.core.system.mapper.FormConfigMapper;
import com.cornerstone.core.system.mapper.ListConfigMapper;
import com.cornerstone.core.system.service.FormConfigService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class FormConfigServiceImpl implements FormConfigService {

    private static final String MODE_VIEW = "view";
    /**
     * 列表弹窗字段定义：提供新增/编辑弹窗的字段与布局；
     * 可选 submit.payload 声明提交字段策略，接口仍由列表操作卡片 / crud_json 承担。
     */
    private static final String MODE_DIALOG = "dialog";

    private static final Set<String> MODES = Set.of("create", "edit", "view", "action", MODE_DIALOG);
    private static final Set<String> CONTAINERS = Set.of("dialog", "drawer");
    private static final Set<String> DATA_SOURCE_TYPES = Set.of("none", "row", "api");
    private static final Set<String> SUBMIT_METHODS = Set.of("POST", "PUT", "DELETE", "GET");

    /** 可编辑表单的控件类型，与前端 ConfigurableForm 对齐 */
    private static final Set<String> EDIT_FIELD_TYPES = Set.of(
        "input", "password", "textarea", "number", "select", "dict-select", "switch",
        "checkbox-group", "radio", "permission-groups", "date", "tags", "code-list", "custom");

    /** 只读详情的字段类型，与前端 ConfigurableDetail 对齐 */
    private static final Set<String> VIEW_FIELD_TYPES = Set.of(
        "text", "pre", "json", "datetime", "date", "number", "boolean", "tags", "map",
        "dict", "renderer", "custom");

    private final FormConfigMapper formConfigMapper;
    private final ListConfigMapper listConfigMapper;
    private final ObjectMapper objectMapper;

    public FormConfigServiceImpl(FormConfigMapper formConfigMapper, ListConfigMapper listConfigMapper,
                                 ObjectMapper objectMapper) {
        this.formConfigMapper = formConfigMapper;
        this.listConfigMapper = listConfigMapper;
        this.objectMapper = objectMapper;
    }

    @Override
    public List<FormConfigView> listFormConfigs(String keyword, String resourceCode, String mode,
                                                String status) {
        LambdaQueryWrapper<FormConfigEntity> wrapper = new LambdaQueryWrapper<FormConfigEntity>()
            .eq(StringUtils.hasText(resourceCode), FormConfigEntity::getResourceCode, resourceCode)
            .eq(StringUtils.hasText(mode), FormConfigEntity::getMode, mode)
            .eq(StringUtils.hasText(status), FormConfigEntity::getStatus, status)
            .orderByAsc(FormConfigEntity::getSortNo)
            .orderByAsc(FormConfigEntity::getFormKey);
        if (StringUtils.hasText(keyword)) {
            String trimmed = keyword.trim();
            wrapper.and(inner -> inner
                .like(FormConfigEntity::getFormKey, trimmed)
                .or()
                .like(FormConfigEntity::getFormName, trimmed));
        }
        // 管理页左树按菜单归类：表单自身只有 resourceCode，菜单归属在同资源的列表配置上。
        // 这里一次性取出 resourceCode → menuCode，避免逐条查列表配置。
        Map<String, String> menuCodeByResource = resourceMenuCodes();
        return formConfigMapper.selectList(wrapper).stream()
            .map(entity -> toView(entity, menuCodeByResource.get(entity.getResourceCode())))
            .toList();
    }

    /** 列表资源配置里的 resourceCode → menuCode；未挂菜单或跨资源表单不会出现在映射里 */
    private Map<String, String> resourceMenuCodes() {
        List<ListConfigEntity> configs = listConfigMapper.selectList(
            new QueryWrapper<ListConfigEntity>().select("resource_code", "menu_code"));
        Map<String, String> mapping = new LinkedHashMap<>();
        if (configs == null) {
            return mapping;
        }
        for (ListConfigEntity config : configs) {
            if (StringUtils.hasText(config.getResourceCode()) && StringUtils.hasText(config.getMenuCode())) {
                mapping.putIfAbsent(config.getResourceCode(), config.getMenuCode());
            }
        }
        return mapping;
    }

    @Override
    public Map<String, FormConfigDefinitionView> getDefinitions(List<String> formKeys) {
        if (formKeys == null || formKeys.isEmpty()) {
            return Map.of();
        }
        List<String> distinct = formKeys.stream()
            .filter(StringUtils::hasText)
            .distinct()
            .toList();
        if (distinct.isEmpty()) {
            return Map.of();
        }
        if (distinct.size() > 100) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "一次最多加载100个表单定义");
        }
        List<FormConfigEntity> entities = formConfigMapper.selectList(
            new LambdaQueryWrapper<FormConfigEntity>()
                .in(FormConfigEntity::getFormKey, distinct)
                .eq(FormConfigEntity::getStatus, CommonStatus.ACTIVE));
        Map<String, FormConfigEntity> byKey = new LinkedHashMap<>();
        for (FormConfigEntity entity : entities) {
            byKey.put(entity.getFormKey(), entity);
        }
        Map<String, FormConfigDefinitionView> result = new LinkedHashMap<>();
        for (String key : distinct) {
            FormConfigEntity entity = byKey.get(key);
            if (entity != null) {
                result.put(key, toDefinition(entity));
            }
        }
        return result;
    }

    @Override
    public List<FormConfigOptionView> listFormOptions(String keyword) {
        LambdaQueryWrapper<FormConfigEntity> wrapper = new LambdaQueryWrapper<FormConfigEntity>()
            .eq(FormConfigEntity::getStatus, CommonStatus.ACTIVE)
            .orderByAsc(FormConfigEntity::getSortNo)
            .orderByAsc(FormConfigEntity::getFormKey);
        if (StringUtils.hasText(keyword)) {
            String trimmed = keyword.trim();
            wrapper.and(inner -> inner
                .like(FormConfigEntity::getFormKey, trimmed)
                .or()
                .like(FormConfigEntity::getFormName, trimmed));
        }
        return formConfigMapper.selectList(wrapper).stream()
            .map(entity -> new FormConfigOptionView(
                entity.getFormKey(),
                entity.getFormName(),
                entity.getGroupName(),
                entity.getResourceCode(),
                entity.getMode(),
                entity.getContainer()))
            .toList();
    }

    @Override
    public List<FormConfigUsageView> findUsages(Long id) {
        return findUsagesByKey(requireFormConfig(id).getFormKey());
    }

    /**
     * 逐条解析 actions_json 做 formKey 精确匹配。
     * 不用 LIKE：空白/转义写法不同会漏，前缀相同的键（detail 与 detail-2）会误判。
     */
    private List<FormConfigUsageView> findUsagesByKey(String formKey) {
        if (!StringUtils.hasText(formKey)) {
            return List.of();
        }
        // 用字符串列名而不是 Lambda：这里只取使用处需要的几列，避免把大字段全读出来
        List<ListConfigEntity> configs = listConfigMapper.selectList(
            new QueryWrapper<ListConfigEntity>()
                .select("id", "resource_code", "resource_name", "menu_code", "status",
                    "actions_json", "dialog_json")
                .orderByAsc("resource_code")
                .orderByAsc("id"));
        List<FormConfigUsageView> usages = new ArrayList<>();
        for (ListConfigEntity config : configs) {
            // 列表配置的 dialog_json.formKey 指向「新增/编辑弹窗」表单；
            // 这条引用不走 actions_json，删除守卫必须同样扫描，否则会放过正在使用的弹窗表单。
            if (matchesDialogFormKey(config.getDialogJson(), formKey)) {
                usages.add(new FormConfigUsageView(
                    config.getId(),
                    config.getResourceCode(),
                    config.getResourceName(),
                    config.getMenuCode(),
                    config.getStatus(),
                    "dialog",
                    "新增/编辑弹窗",
                    "dialog",
                    "create/edit"));
            }
            if (!StringUtils.hasText(config.getActionsJson())) {
                continue;
            }
            JsonNode actions;
            try {
                actions = objectMapper.readTree(config.getActionsJson());
            } catch (JsonProcessingException exception) {
                // 损坏的列表配置由列表配置页自己修复，这里跳过，不阻断表单删除
                continue;
            }
            if (actions == null || !actions.isArray()) {
                continue;
            }
            for (JsonNode action : actions) {
                if (action == null || !action.isObject()) {
                    continue;
                }
                JsonNode keyNode = action.get("formKey");
                if (keyNode == null || !keyNode.isTextual() || !formKey.equals(keyNode.asText())) {
                    continue;
                }
                usages.add(new FormConfigUsageView(
                    config.getId(),
                    config.getResourceCode(),
                    config.getResourceName(),
                    config.getMenuCode(),
                    config.getStatus(),
                    textOf(action, "action"),
                    textOf(action, "label"),
                    textOf(action, "position"),
                    textOf(action, "actionType")));
            }
        }
        return usages;
    }

    /** dialog_json.formKey 是否指向目标表单；损坏的 JSON 直接跳过，不阻断表单删除 */
    private boolean matchesDialogFormKey(String dialogJson, String formKey) {
        if (!StringUtils.hasText(dialogJson)) {
            return false;
        }
        try {
            JsonNode dialog = objectMapper.readTree(dialogJson);
            if (dialog == null || !dialog.isObject()) {
                return false;
            }
            JsonNode keyNode = dialog.get("formKey");
            return keyNode != null && keyNode.isTextual() && formKey.equals(keyNode.asText());
        } catch (JsonProcessingException exception) {
            return false;
        }
    }

    @Override
    @Transactional
    public FormConfigView createFormConfig(FormConfigCreateRequest request) {
        validateModeAndContainer(request.mode(), request.container());
        validateStatus(request.status());
        validateConfig(request.configJson(), request.mode());
        assertUniqueFormKey(request.formKey());

        FormConfigEntity entity = new FormConfigEntity();
        entity.setFormKey(request.formKey());
        entity.setFormName(request.formName());
        entity.setGroupName(request.groupName());
        entity.setResourceCode(request.resourceCode());
        entity.setMode(request.mode());
        entity.setContainer(defaultContainer(request.container()));
        entity.setConfigJson(request.configJson());
        entity.setSubmitPermission(request.submitPermission());
        entity.setSubmitFeatureKeys(request.submitFeatureKeys());
        entity.setStatus(request.status());
        entity.setSortNo(request.sortNo() == null ? 0 : request.sortNo());
        entity.setVersion(0);
        entity.setRemark(request.remark());
        try {
            formConfigMapper.insert(entity);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "表单键已存在：" + request.formKey());
        }
        return toView(entity);
    }

    @Override
    @Transactional
    public FormConfigView updateFormConfig(Long id, FormConfigUpdateRequest request) {
        FormConfigEntity entity = requireFormConfig(id);
        validateModeAndContainer(request.mode(), request.container());
        validateStatus(request.status());
        validateConfig(request.configJson(), request.mode());

        int oldVersion = entity.getVersion() == null ? 0 : entity.getVersion();
        if (request.version() == null || !request.version().equals(oldVersion)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "表单配置已被他人修改，请刷新后重试");
        }

        // 只提交本次变更的字段：不要把 selectById 读出的 createdAt/updatedAt 原值再写回去，
        // 否则会覆盖数据库的 ON UPDATE CURRENT_TIMESTAMP，更新时间看起来没变。
        FormConfigEntity patch = new FormConfigEntity();
        patch.setFormName(request.formName());
        patch.setGroupName(request.groupName());
        patch.setResourceCode(request.resourceCode());
        patch.setMode(request.mode());
        patch.setContainer(defaultContainer(request.container()));
        patch.setConfigJson(request.configJson());
        patch.setSubmitPermission(request.submitPermission());
        patch.setSubmitFeatureKeys(request.submitFeatureKeys());
        patch.setStatus(request.status());
        patch.setSortNo(request.sortNo() == null ? 0 : request.sortNo());
        patch.setRemark(request.remark());
        patch.setVersion(oldVersion + 1);

        // 按 version 条件更新，避免“读到旧版本→并发写入”覆盖他人修改；更新 0 行即视为冲突
        int rows = formConfigMapper.update(patch, new LambdaUpdateWrapper<FormConfigEntity>()
            .eq(FormConfigEntity::getId, id)
            .eq(FormConfigEntity::getVersion, oldVersion));
        if (rows == 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "表单配置已被他人修改，请刷新后重试");
        }
        // 重新查一次，让返回的 updatedAt/version 与库内一致
        return toView(requireFormConfig(id));
    }

    @Override
    @Transactional
    public FormConfigView updateFormConfigStatus(Long id, FormConfigStatusRequest request) {
        validateStatus(request.status());
        FormConfigEntity entity = requireFormConfig(id);
        int oldVersion = entity.getVersion() == null ? 0 : entity.getVersion();
        if (request.version() == null || !request.version().equals(oldVersion)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "表单配置已被他人修改，请刷新后重试");
        }
        if (request.status().equals(entity.getStatus())) {
            return toView(entity);
        }

        FormConfigEntity patch = new FormConfigEntity();
        patch.setStatus(request.status());
        patch.setVersion(oldVersion + 1);
        int rows = formConfigMapper.update(patch, new LambdaUpdateWrapper<FormConfigEntity>()
            .eq(FormConfigEntity::getId, id)
            .eq(FormConfigEntity::getVersion, oldVersion));
        if (rows == 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "表单配置已被他人修改，请刷新后重试");
        }
        return toView(requireFormConfig(id));
    }

    @Override
    @Transactional
    public void deleteFormConfig(Long id) {
        FormConfigEntity entity = requireFormConfig(id);
        List<FormConfigUsageView> usages = findUsagesByKey(entity.getFormKey());
        if (!usages.isEmpty()) {
            String preview = usages.stream()
                .limit(3)
                .map(usage -> (usage.resourceName() == null ? usage.resourceCode() : usage.resourceName())
                    + "「" + usage.actionLabel() + "」")
                .collect(Collectors.joining("、"));
            String suffix = usages.size() > 3 ? " 等 " + usages.size() + " 处" : "";
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "表单仍被" + preview + suffix + "引用，请先在「列表配置」中解除引用，或改为停用");
        }
        formConfigMapper.physicalDeleteById(id);
    }

    private FormConfigEntity requireFormConfig(Long id) {
        FormConfigEntity entity = formConfigMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "表单配置不存在：" + id);
        }
        return entity;
    }

    private void assertUniqueFormKey(String formKey) {
        Long count = formConfigMapper.selectCount(new LambdaQueryWrapper<FormConfigEntity>()
            .eq(FormConfigEntity::getFormKey, formKey));
        if (count != null && count > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "表单键已存在：" + formKey);
        }
    }

    private void validateModeAndContainer(String mode, String container) {
        if (!StringUtils.hasText(mode) || !MODES.contains(mode)) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "表单模式不支持：" + mode + "，可选值 " + MODES);
        }
        if (StringUtils.hasText(container) && !CONTAINERS.contains(container)) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "容器类型不支持：" + container + "，可选值 " + CONTAINERS);
        }
    }

    /** 表单状态必填且只收 启用/停用 两档，口径与 {@link CommonStatus} 对齐 */
    private void validateStatus(String status) {
        if (!StringUtils.hasText(status) || !CommonStatus.ALL.contains(status)) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "表单状态取值无效，可选值：active(启用)/disabled(停用)");
        }
    }

    private String defaultContainer(String container) {
        return StringUtils.hasText(container) ? container : "dialog";
    }

    /**
     * 校验 config_json：整体为对象、fields 非空数组、字段类型与 mode 匹配；
     * dataSource 只允许 none/row/api，api 与 submit 里的接口路径必须是站内相对路径。
     */
    private void validateConfig(String configJson, String mode) {
        JsonNode root;
        try {
            root = objectMapper.readTree(configJson);
        } catch (JsonProcessingException exception) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "表单配置 configJson 不是合法的 JSON：" + exception.getOriginalMessage());
        }
        if (root == null || !root.isObject()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "表单配置 configJson 必须是 JSON 对象");
        }

        JsonNode fields = root.get("fields");
        if (fields == null || !fields.isArray() || fields.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "表单配置缺少非空的 fields 数组");
        }
        Set<String> allowedTypes = MODE_VIEW.equals(mode) ? VIEW_FIELD_TYPES : EDIT_FIELD_TYPES;
        Set<String> fieldNames = new HashSet<>();
        for (int i = 0; i < fields.size(); i++) {
            JsonNode field = fields.get(i);
            if (field == null || !field.isObject()) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "fields[" + i + "] 必须是 JSON 对象");
            }
            String name = textOf(field, "field");
            String label = textOf(field, "label");
            String type = textOf(field, "type");
            if (!StringUtils.hasText(name) || !StringUtils.hasText(label) || !StringUtils.hasText(type)) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "fields[" + i + "] 的 field/label/type 均为必填");
            }
            if (!allowedTypes.contains(type)) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "fields[" + i + "] 的控件类型不支持：" + type + "，可选值 " + allowedTypes);
            }
            fieldNames.add(name.trim());
        }

        JsonNode dataSource = root.get("dataSource");
        if (dataSource != null && !dataSource.isNull()) {
            validateDataSource(dataSource);
        }
        // dialog 模式不要求 submit 分支，但允许 submit.payload 声明提交字段策略；
        // 其余可提交模式仍走 submit 分支校验。
        if (MODE_DIALOG.equals(mode)) {
            validateDialogSubmit(root.get("submit"), fieldNames);
        } else if (!MODE_VIEW.equals(mode)) {
            validateSubmit(root.get("submit"), mode);
        }
    }

    /**
     * dialog 表单的 submit 只允许 payload（提交字段策略）：接口与请求方法由列表操作卡片
     * 或 crud_json 承担，写在这里不会生效。字段名必须存在于本表单 fields，
     * 避免拼写错误导致运行时静默丢字段。
     */
    private void validateDialogSubmit(JsonNode submit, Set<String> fieldNames) {
        if (submit == null || submit.isNull()) {
            return;
        }
        if (!submit.isObject()) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "列表弹窗表单的 submit 必须是 JSON 对象");
        }
        var keys = submit.fieldNames();
        while (keys.hasNext()) {
            String key = keys.next();
            if (!"payload".equals(key)) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "列表弹窗表单的 submit 只支持 payload（提交字段策略），不支持 " + key
                        + "；接口请在「列表配置 → 操作」卡片里配置");
            }
        }
        JsonNode payload = submit.get("payload");
        if (payload == null || payload.isNull()) {
            return;
        }
        if (!payload.isObject()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "submit.payload 必须是 JSON 对象");
        }
        for (String modeKey : List.of("create", "update")) {
            JsonNode rule = payload.get(modeKey);
            if (rule == null || rule.isNull()) {
                continue;
            }
            if (!rule.isObject()) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "submit.payload." + modeKey + " 必须是 JSON 对象");
            }
            for (String listKey : List.of("fields", "trim", "emptyToNull")) {
                validatePayloadFieldNames(rule.get(listKey),
                    "submit.payload." + modeKey + "." + listKey, fieldNames);
            }
        }
    }

    /** 提交字段数组：只能是本表单已定义的非空字段名 */
    private void validatePayloadFieldNames(JsonNode node, String label, Set<String> fieldNames) {
        if (node == null || node.isNull()) {
            return;
        }
        if (!node.isArray()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, label + " 必须是字符串数组");
        }
        for (int i = 0; i < node.size(); i++) {
            JsonNode item = node.get(i);
            if (item == null || !item.isTextual() || item.asText().isBlank()) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    label + "[" + i + "] 必须是非空字段名");
            }
            String name = item.asText().trim();
            if (!fieldNames.contains(name)) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    label + " 含本表单不存在的字段：" + name);
            }
        }
    }

    private void validateDataSource(JsonNode dataSource) {
        if (!dataSource.isObject()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "dataSource 必须是 JSON 对象");
        }
        String type = textOf(dataSource, "type");
        if (!StringUtils.hasText(type)) {
            type = "none";
        }
        if (!DATA_SOURCE_TYPES.contains(type)) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "dataSource.type 不支持：" + type + "，可选值 " + DATA_SOURCE_TYPES);
        }
        if ("api".equals(type)) {
            assertRelativeApi(textOf(dataSource, "api"), "dataSource.api");
            assertExpressionMap(dataSource.get("path"), "dataSource.path");
            assertExpressionMap(dataSource.get("query"), "dataSource.query");
            assertExpressionMap(dataSource.get("map"), "dataSource.map");
        }
    }

    private void validateSubmit(JsonNode submit, String mode) {
        if (submit == null || !submit.isObject()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "可提交表单必须配置 submit 对象");
        }
        String branchName = switch (mode) {
            case "create" -> "create";
            case "edit" -> "update";
            case "action" -> "action";
            default -> throw new BusinessException(ResultCode.BAD_REQUEST, "表单模式不支持提交：" + mode);
        };
        JsonNode branch = submit.get(branchName);
        if (branch == null || !branch.isObject()) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "submit." + branchName + " 未配置，mode=" + mode + " 的表单必须配置对应提交分支");
        }
        assertRelativeApi(textOf(branch, "api"), "submit." + branchName + ".api");
        String method = textOf(branch, "method");
        if (StringUtils.hasText(method) && !SUBMIT_METHODS.contains(method.toUpperCase())) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "submit." + branchName + ".method 不支持：" + method + "，可选值 " + SUBMIT_METHODS);
        }
        assertExpressionMap(branch.get("path"), "submit." + branchName + ".path");
        assertExpressionMap(branch.get("query"), "submit." + branchName + ".query");
        assertExpressionMap(branch.get("payload"), "submit." + branchName + ".payload");
    }

    /** 接口路径只允许站内相对路径，拒绝外链、路径穿越与协议相对地址 */
    private void assertRelativeApi(String api, String label) {
        if (!StringUtils.hasText(api)
            || !api.startsWith("/")
            || api.startsWith("//")
            || api.contains("://")
            || api.contains("..")
            || api.contains("\\")
            || api.contains(" ")) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                label + " 必须是以 / 开头的站内相对路径，且不能包含 ..、反斜杠或空格");
        }
    }

    /** 表达式映射：值必须是字符串表达式，或 { "const": 任意值 } */
    private void assertExpressionMap(JsonNode node, String label) {
        if (node == null || node.isNull()) {
            return;
        }
        if (!node.isObject()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, label + " 必须是 JSON 对象");
        }
        var iterator = node.fields();
        while (iterator.hasNext()) {
            Map.Entry<String, JsonNode> entry = iterator.next();
            JsonNode value = entry.getValue();
            boolean valid = value.isTextual()
                || (value.isObject() && value.size() == 1 && value.has("const"));
            if (!valid) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    label + "." + entry.getKey() + " 必须是字符串表达式或 {\"const\": ...}");
            }
        }
    }

    private String textOf(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value != null && value.isTextual() ? value.asText() : null;
    }

    private FormConfigView toView(FormConfigEntity entity) {
        return toView(entity, null);
    }

    private FormConfigView toView(FormConfigEntity entity, String menuCode) {
        return new FormConfigView(
            entity.getId(),
            entity.getFormKey(),
            entity.getFormName(),
            entity.getGroupName(),
            entity.getResourceCode(),
            menuCode,
            entity.getMode(),
            entity.getContainer(),
            entity.getConfigJson(),
            entity.getSubmitPermission(),
            entity.getSubmitFeatureKeys(),
            entity.getStatus(),
            entity.getSortNo(),
            entity.getVersion(),
            entity.getRemark(),
            entity.getCreatedAt(),
            entity.getUpdatedAt()
        );
    }

    private FormConfigDefinitionView toDefinition(FormConfigEntity entity) {
        return new FormConfigDefinitionView(
            entity.getFormKey(),
            entity.getFormName(),
            entity.getMode(),
            entity.getContainer(),
            entity.getConfigJson(),
            entity.getSubmitPermission(),
            entity.getSubmitFeatureKeys()
        );
    }
}
