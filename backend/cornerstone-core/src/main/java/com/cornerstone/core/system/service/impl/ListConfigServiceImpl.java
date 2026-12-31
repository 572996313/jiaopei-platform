package com.cornerstone.core.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.cornerstone.core.common.api.PageResult;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.model.QueryDefinition;
import com.cornerstone.core.common.status.CommonStatus;
import com.cornerstone.core.system.domain.SystemFeatureEntity;
import com.cornerstone.core.system.domain.SystemMenuEntity;
import com.cornerstone.core.system.domain.entity.ListConfigEntity;
import com.cornerstone.core.system.dto.ListConfigCreateRequest;
import com.cornerstone.core.system.dto.ListConfigMenuCountsView;
import com.cornerstone.core.system.dto.ListConfigOptionView;
import com.cornerstone.core.system.dto.ListConfigPageQuery;
import com.cornerstone.core.system.dto.ListConfigReferenceView;
import com.cornerstone.core.system.dto.ListConfigUpdateRequest;
import com.cornerstone.core.system.dto.ListConfigView;
import com.cornerstone.core.system.mapper.ListConfigMapper;
import com.cornerstone.core.system.mapper.SystemFeatureMapper;
import com.cornerstone.core.system.mapper.SystemMenuMapper;
import com.cornerstone.core.system.list.ListQueryMeta;
import com.cornerstone.core.system.service.ListConfigService;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class ListConfigServiceImpl implements ListConfigService {

    /** 可关联的菜单节点类型:只有页面节点(menu)能挂列表配置,目录与按钮不承载列表 */
    private static final String MENU_TYPE_PAGE = "menu";

    /**
     * tree-list 模板把左树配置声明在菜单 props_json 的这个键上。
     * 该键的引用是强契约:被引用配置必须显式 paged=false(见 requireFullListForTreeReferences),
     * 键名改动时这里与前端组件注册表要同步。
     */
    private static final String PROP_KEY_TREE_RESOURCE_CODE = "treeResourceCode";

    /** 归类树的菜单范围:与 SystemMenuServiceImpl.listConfigMenuOptions 同口径(后台端目录+页面) */
    private static final String PORTAL_ADMIN = "admin";
    private static final String MENU_TYPE_CATALOG = "catalog";

    /**
     * 管理页分页查询:可查/可排字段来自实体上的 {@code @QueryField},
     * 默认序由资源编码注解声明(resourceCode ASC),客户端字符串只当白名单键。
     */
    private static final QueryDefinition<ListConfigEntity> QUERY =
        QueryDefinition.of(ListConfigEntity.class);

    /** 列渲染类型:文本(默认)/日期时间/字典/布尔/标签数组/静态值映射 */
    private static final Set<String> COLUMN_TYPES = Set.of("text", "datetime", "dict", "boolean", "tags", "map");

    /** 列固定方向:宽表横向滚动时钉住首/尾列,缺省不固定 */
    private static final Set<String> COLUMN_FIXED_DIRECTIONS = Set.of("left", "right");

    /** 数据单元格对齐(表头不受影响,前端全站固定居中),缺省 left */
    private static final Set<String> COLUMN_ALIGNMENTS = Set.of("left", "center", "right");

    /** 敏感字段展示方式:缺省按实体注解;MASK=脱敏+小眼睛,PLAIN=明文(需查看能力),NEVER=不展示 */
    private static final Set<String> COLUMN_SENSITIVE_DISPLAYS = Set.of("MASK", "PLAIN", "NEVER");

    /**
     * 列底栏统计方式:sum=合计、avg=平均值,缺省不统计。
     * 只校验拼写;字段本身是否可统计(数字列)由取数时后端决定——MySQL 对非数字列
     * 求 SUM/AVG 会返回 0 而不报错,属配置人员的责任。
     */
    private static final Set<String> COLUMN_AGGREGATES = Set.of("sum", "avg");

    /** 页面默认排序最多几列:与后端 PageSortSupport 的多列上限保持一致 */
    private static final int MAX_PAGE_SORT_COLUMNS = 5;

    /**
     * 查询控件类型:输入框(默认)/下拉/字典下拉/日期/日期区间/日期时间区间/自定义宿主插槽。
     * 自定义控件(type=custom)由宿主页面提供 #query-&lt;modelKey&gt; 插槽，配置里只记 field/label/options。
     */
    private static final Set<String> QUERY_FIELD_TYPES = Set.of(
        "input", "select", "dict-select", "date", "daterange", "datetimerange", "custom");

    /** 查询控件类型的中文可选值提示(固定顺序,避免 Set 迭代顺序导致报错文案漂移) */
    private static final String QUERY_FIELD_TYPE_HINT =
        "input、select、dict-select、date、daterange、datetimerange、custom";

    /** 查询操作符:与后端 QueryConditionSupport / 消息事件条件同一套词表（isNull/isNotNull 为空值判断） */
    private static final Set<String> QUERY_OPERATORS =
        Set.of("eq", "ne", "gt", "gte", "lt", "lte", "contains", "in", "isNull", "isNotNull");

    /** 关键字最多匹配几个字段:与 QueryDefinition 的上限保持一致 */
    private static final int MAX_KEYWORD_FIELDS = 20;

    /** 按钮位置:表格上方工具栏 / 行内操作列 */
    private static final Set<String> ACTION_POSITIONS = Set.of("toolbar", "row");
    /** 工具栏分区保留键：primary=最左独立主操作区，inline=连体按钮组；其余任意键=菜单分组 */
    private static final Set<String> ACTION_RESERVED_GROUPS = Set.of("primary", "inline");
    private static final int ACTION_GROUP_MAX_LENGTH = 32;
    private static final int ACTION_GROUP_LABEL_MAX_LENGTH = 16;

    /** 按钮样式,与 Element Plus button type 对齐 */
    private static final Set<String> ACTION_BUTTON_TYPES = Set.of("primary", "default", "text", "danger");

    /** 按钮内置动作类型:与前端 CrudActionType 对齐(重置密码/分配角色这类业务动作一律 custom) */
    private static final Set<String> ACTION_TYPES = Set.of(
        "create", "edit", "delete", "batch-delete", "toggle-status",
        "form", "download", "request", "custom");

    /** 工具栏动作勾选数量:single=恰好一条;multi/不配=不限制 */
    private static final Set<String> ACTION_SELECTION_MODES = Set.of("single", "multi");

    /** 动作级提交支持的 HTTP 方法(前端 request 层只有这几种,不支持 PATCH;GET 用于 download) */
    private static final Set<String> ACTION_SUBMIT_METHODS = Set.of("GET", "POST", "PUT", "DELETE");

    /** 通用 CRUD 配置只支持 REST 约定;非 REST 页面继续由宿主代码接入 */
    private static final String CRUD_API_MODE_REST = "rest";

    /** 行规则算子:与前端 configCrud.ts 的 compileRowRule 保持一致 */
    private static final Set<String> ROW_RULE_OPERATORS = Set.of(
        "eq", "ne", "in", "notIn", "empty", "notEmpty", "truthy", "falsy");

    /** 行规则算子提示(固定顺序,避免 Set 迭代顺序导致报错文案漂移) */
    private static final String ROW_RULE_OPERATOR_HINT =
        "eq、ne、in、notIn、empty、notEmpty、truthy、falsy";

    /**
     * 表单控件类型(与前端 ConfigurableForm 控件枚举对齐)。
     * date=日期选择(值格式 YYYY-MM-DD);tags=标签组(值以数组提交);
     * code-list=编码清单(文本域录入,按逗号/换行拆成字符串数组提交);
     * custom=复合控件,由宿主用 #field-xxx 具名插槽渲染
     * (如学员学号要带编号规则建议号,普通输入框装不下)。
     */
    private static final Set<String> FORM_FIELD_TYPES = Set.of(
        "input", "password", "textarea", "number", "select", "dict-select",
        "switch", "checkbox-group", "radio", "permission-groups", "date", "tags", "code-list", "custom");

    /**
     * 表单控件类型的中文可选值提示。报错文案不用 FORM_FIELD_TYPES 直接拼接:
     * Set.of 的迭代顺序每次 JVM 启动都不同,拼进报错会让操作员以为是脏数据。
     */
    private static final String FORM_FIELD_TYPE_HINT =
        "input、password、textarea、number、select、dict-select、switch、"
            + "checkbox-group、radio、permission-groups、date、tags、code-list、custom";

    /** 表单显示/禁用模式取值 */
    private static final Set<String> FORM_MODES = Set.of("create", "edit");

    private final ListConfigMapper listConfigMapper;
    private final SystemMenuMapper systemMenuMapper;
    /** 按钮显隐按页面功能授权（featureKey），保存时校验功能确实属于该页面 */
    private final SystemFeatureMapper systemFeatureMapper;
    private final ObjectMapper objectMapper;

    public ListConfigServiceImpl(ListConfigMapper listConfigMapper, SystemMenuMapper systemMenuMapper,
                                 SystemFeatureMapper systemFeatureMapper, ObjectMapper objectMapper) {
        this.listConfigMapper = listConfigMapper;
        this.systemMenuMapper = systemMenuMapper;
        this.systemFeatureMapper = systemFeatureMapper;
        this.objectMapper = objectMapper;
    }

    @Override
    public PageResult<ListConfigView> pageConfigs(ListConfigPageQuery query) {
        QueryWrapper<ListConfigEntity> wrapper = QUERY.newWrapper();
        // 关键字候选字段由实体 keyword=true 声明,这里只负责把值交给框架
        QUERY.applyKeyword(wrapper, query.getKeyword(), query.getKeywordFields());
        applyMenuScope(wrapper, query.getMenuCode(), query.getUnlinked());
        String status = query.getStatus();
        if (StringUtils.hasText(status)) {
            wrapper.eq(QUERY.column("status"), status.trim());
        }
        // conditions + 排序(白名单)一次应用,未传 sortField 时落到实体的默认序
        QUERY.apply(wrapper, query);

        Page<ListConfigEntity> page = listConfigMapper.selectPage(
            query.toPage(), wrapper);
        return PageResult.of(page, this::toView);
    }

    @Override
    public ListConfigMenuCountsView menuConfigCounts() {
        Set<String> linkedCodes = adminMenuCodes();
        // 只取 menu_code 一列:分类在服务端做,避免把 JSON 大字段拖回来再在前端 join
        List<ListConfigEntity> rows = listConfigMapper.selectList(new LambdaQueryWrapper<ListConfigEntity>()
            .select(ListConfigEntity::getMenuCode));
        Map<String, Integer> counts = new LinkedHashMap<>();
        long unlinked = 0;
        for (ListConfigEntity row : rows) {
            String code = normalizeMenuCode(row.getMenuCode());
            if (code != null && linkedCodes.contains(code)) {
                counts.merge(code, 1, Integer::sum);
            } else {
                unlinked += 1;
            }
        }
        return new ListConfigMenuCountsView(counts, rows.size(), unlinked);
    }

    @Override
    public List<ListConfigOptionView> listOptions() {
        // 只查下拉需要的几列：菜单编辑器不需要列/表单这类 JSON 大字段;
        // page_json 是几百字节的小壳,带上它才能给「左树列表配置」标记 paged,前端只列全量配置
        return listConfigMapper.selectList(new LambdaQueryWrapper<ListConfigEntity>()
                .select(ListConfigEntity::getId, ListConfigEntity::getResourceCode,
                    ListConfigEntity::getResourceName, ListConfigEntity::getMenuCode,
                    ListConfigEntity::getStatus, ListConfigEntity::getPageJson)
                .orderByAsc(ListConfigEntity::getResourceCode))
            .stream()
            .map(entity -> new ListConfigOptionView(entity.getId(), entity.getResourceCode(),
                entity.getResourceName(), entity.getMenuCode(), entity.getStatus(),
                resolvePagedFlag(entity.getPageJson())))
            .toList();
    }

    /**
     * page_json 里显式配置的 paged 标记;未配置(前端按默认分页渲染)或 JSON 非法都返回 null。
     * 只有明确 paged=false 的配置才允许当左树(见 requireFullListForTreeReferences)。
     */
    private Boolean resolvePagedFlag(String pageJson) {
        if (!StringUtils.hasText(pageJson)) {
            return null;
        }
        try {
            Map<String, Object> page = objectMapper.readValue(pageJson,
                new TypeReference<Map<String, Object>>() {
                });
            return page.get("paged") instanceof Boolean paged ? paged : null;
        } catch (JsonProcessingException exception) {
            return null;
        }
    }

    @Override
    public List<ListConfigReferenceView> findReferences(String resourceCode) {
        if (!StringUtils.hasText(resourceCode)) {
            return List.of();
        }
        // 引用关系从菜单行现场派生,不维护登记表:登记表本身要人维护,会成为新的漂移源。
        // props_json 用 LIKE 预筛(菜单表只有几百行),Java 侧再按「值恰等于资源编码」精确匹配,
        // 避免备注/路径等子串误报。
        List<SystemMenuEntity> candidates = systemMenuMapper.selectList(
            new LambdaQueryWrapper<SystemMenuEntity>()
                .like(SystemMenuEntity::getPropsJson, resourceCode));
        List<ListConfigReferenceView> references = new ArrayList<>();
        for (SystemMenuEntity menu : candidates) {
            List<String> propKeys = matchedPropKeys(menu.getPropsJson(), resourceCode);
            if (!propKeys.isEmpty()) {
                references.add(new ListConfigReferenceView(menu.getId(), menu.getMenuCode(),
                    menu.getMenuName(), menu.getPath(), menu.getComponent(), propKeys));
            }
        }
        return references;
    }

    /** props_json 里值恰为 resourceCode 的键集;JSON 非法/非对象返回空集(历史脏数据不误报) */
    private List<String> matchedPropKeys(String propsJson, String resourceCode) {
        if (!StringUtils.hasText(propsJson)) {
            return List.of();
        }
        try {
            Map<String, Object> props = objectMapper.readValue(propsJson,
                new TypeReference<Map<String, Object>>() {
                });
            List<String> keys = new ArrayList<>();
            for (Map.Entry<String, Object> entry : props.entrySet()) {
                if (resourceCode.equals(entry.getValue())) {
                    keys.add(entry.getKey());
                }
            }
            return keys;
        } catch (JsonProcessingException exception) {
            return List.of();
        }
    }

    /**
     * 左树引用契约:被 tree-list 模板菜单(props_json.treeResourceCode)引用的配置必须显式
     * paged=false——分页端点只回第一页,左树会缺节点、父子断裂后孤儿节点还会被错误提升成顶级,
     * 这类「看起来正常」的坏树比直接报错更难排查,所以保存时就拦下。
     * 前端 TreeListPage 的运行时提示是同一契约的兜底,两处文案口径一致。
     */
    private void requireFullListForTreeReferences(String resourceCode, String pageJson) {
        List<String> treeMenuLabels = findReferences(resourceCode).stream()
            .filter(reference -> reference.propKeys().contains(PROP_KEY_TREE_RESOURCE_CODE))
            .map(reference -> reference.menuName() + "(" + reference.menuCode() + ")")
            .toList();
        if (treeMenuLabels.isEmpty()) {
            return;
        }
        // pageJson 的结构合法性已由 validatePageShell 校验,这里只取 paged 标记
        Object rawPaged = StringUtils.hasText(pageJson)
            ? parseObject(pageJson, "页面壳配置 pageJson").get("paged")
            : null;
        if (!Boolean.FALSE.equals(rawPaged)) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "本配置被菜单 " + String.join("、", treeMenuLabels)
                    + " 当作左树引用,左树必须全量取数,请在「页面设置」里保持关闭分页(paged=false)后再保存");
        }
    }

    @Override
    public String findResourceCodeByEndpoint(String endpoint) {
        if (!StringUtils.hasText(endpoint)) {
            return null;
        }
        List<ListConfigEntity> rows = listConfigMapper.selectList(new LambdaQueryWrapper<ListConfigEntity>()
            .select(ListConfigEntity::getResourceCode, ListConfigEntity::getEndpoint)
            .eq(ListConfigEntity::getEndpoint, endpoint.trim())
            .eq(ListConfigEntity::getStatus, CommonStatus.ACTIVE)
            .orderByAsc(ListConfigEntity::getId));
        return rows.isEmpty() ? null : rows.get(0).getResourceCode();
    }

    @Override
    @Cacheable(value = "listConfig", key = "#resourceCode", unless = "#result == null")
    public ListConfigView getByResourceCode(String resourceCode) {
        ListConfigEntity entity = listConfigMapper.selectOne(new LambdaQueryWrapper<ListConfigEntity>()
            .eq(ListConfigEntity::getResourceCode, resourceCode)
            .eq(ListConfigEntity::getStatus, CommonStatus.ACTIVE));
        return entity == null ? null : toView(entity);
    }

    @Override
    public ListConfigView getConfig(Long id) {
        return toView(requireConfig(id));
    }

    @Override
    @Transactional
    @CacheEvict(value = "listConfig", allEntries = true)
    public ListConfigView createConfig(ListConfigCreateRequest request) {
        validateEndpoint(request.endpoint());
        String queryTable = normalizeQueryTable(request.queryTable());
        String dataScopeResourceKey = normalizeResourceKey(request.dataScopeResourceKey());
        String queryMetaJson = normalizeOptionalText(request.queryMetaJson());
        validateGenericQuery(request.resourceCode(), request.endpoint(), queryTable,
            dataScopeResourceKey, queryMetaJson);
        validatePayload(request.columnsJson(), request.queryJson());
        String menuCode = normalizeMenuCode(request.menuCode());
        validateActions(request.actionsJson(), menuCode);
        validateForm(request.formJson());
        validatePageShell(request.pageJson(), request.columnsJson());
        // 菜单可能已把该资源编码当左树引用(配置删过又重建的场景),分页壳在保存时就拦下
        requireFullListForTreeReferences(request.resourceCode(), request.pageJson());
        validateDialogShell(request.dialogJson());
        validateCrud(request.crudJson());
        assertUniqueResourceCode(request.resourceCode());
        validateMenuCode(menuCode);

        ListConfigEntity entity = new ListConfigEntity();
        entity.setResourceCode(request.resourceCode());
        entity.setResourceName(request.resourceName());
        entity.setMenuCode(menuCode);
        entity.setEndpoint(request.endpoint());
        entity.setQueryTable(queryTable);
        entity.setDataScopeResourceKey(dataScopeResourceKey);
        entity.setQueryMetaJson(queryMetaJson);
        entity.setPageSize(request.pageSize());
        entity.setColumnsJson(request.columnsJson());
        entity.setQueryJson(request.queryJson());
        entity.setActionsJson(request.actionsJson());
        entity.setFormJson(request.formJson());
        entity.setPageJson(request.pageJson());
        entity.setDialogJson(request.dialogJson());
        entity.setCrudJson(request.crudJson());
        entity.setStatus(CommonStatus.requireValidOrDefault("列表配置状态", request.status()));
        entity.setRemark(request.remark());
        try {
            listConfigMapper.insert(entity);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "列表配置编码已存在：" + request.resourceCode());
        }
        return toView(entity);
    }

    @Override
    @Transactional
    @CacheEvict(value = "listConfig", allEntries = true)
    public ListConfigView updateConfig(Long id, ListConfigUpdateRequest request) {
        ListConfigEntity entity = requireConfig(id);
        validateEndpoint(request.endpoint());
        // 新字段缺省(null)表示保持原值，兼容尚未认识通用查询元数据的旧界面；空串表示清空
        String queryTable = request.queryTable() == null
            ? entity.getQueryTable() : normalizeQueryTable(request.queryTable());
        String dataScopeResourceKey = request.dataScopeResourceKey() == null
            ? entity.getDataScopeResourceKey() : normalizeResourceKey(request.dataScopeResourceKey());
        String queryMetaJson = request.queryMetaJson() == null
            ? entity.getQueryMetaJson() : normalizeOptionalText(request.queryMetaJson());
        validateGenericQuery(entity.getResourceCode(), request.endpoint(), queryTable,
            dataScopeResourceKey, queryMetaJson);
        validatePayload(request.columnsJson(), request.queryJson());
        String menuCode = normalizeMenuCode(request.menuCode());
        validateActions(request.actionsJson(), menuCode);
        validateForm(request.formJson());
        validatePageShell(request.pageJson(), request.columnsJson());
        // 更新不改资源编码,按既有编码查引用方;page_json 为空表示清空壳,前端按默认分页渲染,
        // 对左树引用方同样是破坏,一并拦下
        requireFullListForTreeReferences(entity.getResourceCode(), request.pageJson());
        validateDialogShell(request.dialogJson());
        validateCrud(request.crudJson());
        // 菜单没变就不复查存在性:菜单被删后,其余字段仍应能保存(界面会提示该菜单已不存在)
        if (!java.util.Objects.equals(menuCode, entity.getMenuCode())) {
            validateMenuCode(menuCode);
        }

        entity.setResourceName(request.resourceName());
        entity.setMenuCode(menuCode);
        entity.setEndpoint(request.endpoint());
        entity.setQueryTable(queryTable);
        entity.setDataScopeResourceKey(dataScopeResourceKey);
        entity.setQueryMetaJson(queryMetaJson);
        entity.setPageSize(request.pageSize());
        entity.setColumnsJson(request.columnsJson());
        entity.setQueryJson(request.queryJson());
        entity.setActionsJson(request.actionsJson());
        entity.setFormJson(request.formJson());
        entity.setPageJson(request.pageJson());
        entity.setDialogJson(request.dialogJson());
        entity.setCrudJson(request.crudJson());
        entity.setStatus(CommonStatus.requireValidIfPresent("列表配置状态", request.status()));
        entity.setRemark(request.remark());
        listConfigMapper.updateById(entity);
        return toView(entity);
    }

    @Override
    @Transactional
    @CacheEvict(value = "listConfig", allEntries = true)
    public void deleteConfig(Long id) {
        ListConfigEntity entity = requireConfig(id);
        // 种子配置(id 1-3)允许编辑但不允许删除,避免误删导致系统设置三个列表页不可用
        if (entity.getId() != null && entity.getId() <= 3) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "内置列表配置不允许删除,可改为停用");
        }
        // 删掉被引用的配置,引用它的页面会直接打不开(404/组件降级),必须先改绑再删
        List<String> referencingMenus = findReferences(entity.getResourceCode()).stream()
            .map(reference -> reference.menuName() + "(" + reference.menuCode() + ")")
            .toList();
        if (!referencingMenus.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "列表配置被菜单引用，不允许删除：" + String.join("、", referencingMenus)
                    + "；请先到「菜单管理」把这些页面改绑其它配置，或改用停用");
        }
        listConfigMapper.physicalDeleteById(entity.getId());
    }

    private ListConfigEntity requireConfig(Long id) {
        ListConfigEntity entity = listConfigMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "列表配置不存在：" + id);
        }
        return entity;
    }

    private void assertUniqueResourceCode(String resourceCode) {
        Long count = listConfigMapper.selectCount(new LambdaQueryWrapper<ListConfigEntity>()
            .eq(ListConfigEntity::getResourceCode, resourceCode));
        if (count != null && count > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "列表配置编码已存在：" + resourceCode);
        }
    }

    /** 空串按未关联处理：页面只传一个菜单编码或 null,不把空串写进库 */
    private String normalizeMenuCode(String menuCode) {
        if (menuCode == null || menuCode.isBlank()) {
            return null;
        }
        return menuCode.trim();
    }

    /**
     * 菜单编码必须对应一个页面节点(menu)。目录/按钮不承载列表,挂上去树里也落不到页面;
     * 只校验存在性,不加外键——菜单被删时配置仍保留,界面按"未挂菜单"归类。
     */
    private void validateMenuCode(String menuCode) {
        if (menuCode == null) {
            return;
        }
        Long count = systemMenuMapper.selectCount(new LambdaQueryWrapper<SystemMenuEntity>()
            .eq(SystemMenuEntity::getMenuCode, menuCode)
            .eq(SystemMenuEntity::getMenuType, MENU_TYPE_PAGE));
        if (count == null || count == 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "关联菜单不存在或不是页面节点：" + menuCode);
        }
    }

    /**
     * 左树范围条件:选中目录时展开成其下所有页面编码,选中页面时只匹配自己;
     * 未挂菜单的口径与前端一致——menu_code 为空,或指向的菜单已删除/不是归类树节点。
     * 菜单表只有几百行,后代展开在内存里做,不上递归 CTE。
     */
    private void applyMenuScope(QueryWrapper<ListConfigEntity> wrapper, String menuCode, Boolean unlinked) {
        String scope = normalizeMenuCode(menuCode);
        String column = QUERY.column("menuCode");
        if (scope != null) {
            Set<String> codes = descendantPageCodes(scope);
            if (codes.isEmpty()) {
                // 选中节点已不存在(菜单被删):没有可匹配的页面,直接空页
                wrapper.apply("1 = 0");
                return;
            }
            wrapper.in(column, codes);
            return;
        }
        if (!Boolean.TRUE.equals(unlinked)) {
            return;
        }
        Set<String> linkedCodes = adminMenuCodes();
        wrapper.and(nested -> {
            nested.isNull(column).or().eq(column, "");
            if (!linkedCodes.isEmpty()) {
                nested.or().notIn(column, linkedCodes);
            }
        });
    }

    /** 目录编码 → 其下所有页面(menu)节点编码;页面编码 → 只含自己;编码不存在返回空集 */
    private Set<String> descendantPageCodes(String menuCode) {
        List<SystemMenuEntity> menus = listAdminMenuNodes();
        SystemMenuEntity root = menus.stream()
            .filter(menu -> menuCode.equals(menu.getMenuCode()))
            .findFirst()
            .orElse(null);
        if (root == null) {
            return Set.of();
        }
        Map<Long, List<SystemMenuEntity>> childrenByParent = new LinkedHashMap<>();
        for (SystemMenuEntity menu : menus) {
            if (menu.getParentId() != null) {
                childrenByParent.computeIfAbsent(menu.getParentId(), key -> new ArrayList<>()).add(menu);
            }
        }
        Set<String> codes = new LinkedHashSet<>();
        Deque<SystemMenuEntity> stack = new ArrayDeque<>();
        stack.push(root);
        while (!stack.isEmpty()) {
            SystemMenuEntity node = stack.pop();
            if (MENU_TYPE_PAGE.equals(node.getMenuType())) {
                codes.add(node.getMenuCode());
            }
            for (SystemMenuEntity child : childrenByParent.getOrDefault(node.getId(), List.of())) {
                stack.push(child);
            }
        }
        return codes;
    }

    /**
     * 归类树里存在的菜单编码(后台端目录+页面),与旧前端 menuLabelByCode 的口径一致。
     * 配置若挂在目录编码上(保存时已不允许,属历史脏数据),仍按"已关联"统计,
     * 只是目录节点不展示条数——不要在两处维护出不同的未挂菜单口径。
     */
    private Set<String> adminMenuCodes() {
        Set<String> codes = new HashSet<>();
        for (SystemMenuEntity menu : listAdminMenuNodes()) {
            codes.add(menu.getMenuCode());
        }
        return codes;
    }

    private List<SystemMenuEntity> listAdminMenuNodes() {
        return systemMenuMapper.selectList(new LambdaQueryWrapper<SystemMenuEntity>()
            .eq(SystemMenuEntity::getPortal, PORTAL_ADMIN)
            .in(SystemMenuEntity::getMenuType, MENU_TYPE_CATALOG, MENU_TYPE_PAGE));
    }

    private void validateEndpoint(String endpoint) {
        if (!StringUtils.hasText(endpoint) || !endpoint.startsWith("/")) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "接口路径必须以 / 开头,如 /system/users/page");
        }
    }

    /** 通用查询表名/数据范围资源键只允许小写字母、数字和下划线，避免配置里混入 SQL 片段。 */
    private String normalizeQueryTable(String value) {
        return normalizeIdentifier(value, "通用查询表名 queryTable");
    }

    private String normalizeResourceKey(String value) {
        return normalizeIdentifier(value, "数据范围资源键 dataScopeResourceKey");
    }

    private String normalizeIdentifier(String value, String label) {
        String normalized = normalizeOptionalText(value);
        if (normalized == null) {
            return null;
        }
        if (!normalized.matches("^[a-z][a-z0-9_]{0,63}$")) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                label + " 仅支持小写字母、数字和下划线，且以字母开头：" + normalized);
        }
        return normalized;
    }

    private String normalizeOptionalText(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    /**
     * 校验通用查询元数据：配置了 query_table 时 endpoint 必须指向通用列表路径，
     * query_meta_json 的结构由 {@link ListQueryMeta} 统一解析，避免运行时才发现配置错误。
     */
    private void validateGenericQuery(String resourceCode, String endpoint, String queryTable,
                                      String dataScopeResourceKey, String queryMetaJson) {
        if (queryTable != null) {
            String prefix = "/system/lists/" + resourceCode + "/";
            if (endpoint == null || !endpoint.startsWith(prefix)) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "配置了通用查询表时接口路径必须是 " + prefix + "page 或 " + prefix + "list");
            }
        }
        if (dataScopeResourceKey != null && queryTable == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "配置了数据范围资源键时必须同时配置通用查询表 queryTable");
        }
        ListQueryMeta.parse(queryMetaJson, objectMapper);
    }

    /**
     * 校验列配置与查询条件配置的 JSON 结构:必填字段、渲染类型枚举、
     * 字典列必须带 dictType、映射列必须带 valueMap。非法输入直接拒绝,
     * 避免脏配置导致前端列表页崩溃。
     */
    private void validatePayload(String columnsJson, String queryJson) {
        List<Map<String, Object>> columns = parseArray(columnsJson, "列配置 columnsJson");
        if (columns.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "列配置 columnsJson 不能为空数组");
        }
        for (int i = 0; i < columns.size(); i++) {
            validateColumn(columns.get(i), "列配置[" + i + "]");
        }

        List<Map<String, Object>> queryFields = parseArray(queryJson, "查询条件配置 queryJson");
        // 同一个 field 可配多条(如日期区间的 gte + lte),靠 modelKey 区分前端输入模型;
        // 生效键重复会让两条控件互相覆盖,这里提前拦下。
        Set<String> modelKeys = new HashSet<>();
        for (int i = 0; i < queryFields.size(); i++) {
            Map<String, Object> queryField = queryFields.get(i);
            String where = "查询条件配置[" + i + "]";
            validateQueryField(queryField, where);
            String field = optionalText(queryField, "field");
            String modelKey = optionalText(queryField, "modelKey");
            if (modelKey != null && modelKey.isBlank()) {
                throw new BusinessException(ResultCode.BAD_REQUEST, where + " 的 modelKey 不能为空字符串");
            }
            String effectiveKey = modelKey == null ? field : modelKey;
            if (!modelKeys.add(effectiveKey)) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    where + " 的输入模型键重复：" + effectiveKey
                        + ",同一 field 配多条条件时须用 modelKey 区分");
            }
        }
    }

    private void validateColumn(Map<String, Object> column, String where) {
        requireText(column, "prop", where);
        requireText(column, "label", where);
        String type = optionalText(column, "type");
        if (type != null && !COLUMN_TYPES.contains(type)) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                where + " 的 type 不支持：" + type + ",可选值 " + COLUMN_TYPES);
        }
        if ("dict".equals(type)) {
            requireText(column, "dictType", where);
        }
        if ("map".equals(type)) {
            Object valueMap = column.get("valueMap");
            if (!(valueMap instanceof Map<?, ?> map) || map.isEmpty()) {
                throw new BusinessException(ResultCode.BAD_REQUEST, where + " 的 type=map 时必须提供非空的 valueMap 对象");
            }
        }
        String renderer = optionalText(column, "renderer");
        if (renderer != null && renderer.isBlank()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, where + " 的 renderer 不能为空字符串");
        }
        Object emptyText = column.get("emptyText");
        if (emptyText != null && !(emptyText instanceof String)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, where + " 的 emptyText 只能是字符串");
        }
        String fixed = optionalText(column, "fixed");
        if (fixed != null && !COLUMN_FIXED_DIRECTIONS.contains(fixed)) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                where + " 的 fixed 不支持：" + fixed + ",可选值 " + COLUMN_FIXED_DIRECTIONS + " 或不填");
        }
        String align = optionalText(column, "align");
        if (align != null && !COLUMN_ALIGNMENTS.contains(align)) {
            // 可选值按固定顺序写出来:Set.of 的迭代顺序每次 JVM 启动都不同,拼进报错会让操作员以为是脏数据
            throw new BusinessException(ResultCode.BAD_REQUEST,
                where + " 的 align 不支持：" + align + ",可选值 left、center、right 或不填");
        }
        Object sortable = column.get("sortable");
        if (sortable != null && !(sortable instanceof Boolean)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, where + " 的 sortable 只能是 true 或 false");
        }
        Object sensitiveDisplay = column.get("sensitiveDisplay");
        if (sensitiveDisplay != null) {
            if (!(sensitiveDisplay instanceof String display)) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    where + " 的 sensitiveDisplay 只能是字符串 MASK/PLAIN/NEVER");
            }
            if (!COLUMN_SENSITIVE_DISPLAYS.contains(display)) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    where + " 的 sensitiveDisplay 不支持：" + display + "，可选值 MASK、PLAIN、NEVER");
            }
        }
        String aggregate = optionalText(column, "aggregate");
        if (aggregate != null && !aggregate.isBlank() && !COLUMN_AGGREGATES.contains(aggregate)) {
            // 固定顺序写出可选值,避免 Set 迭代顺序导致报错文案漂移
            throw new BusinessException(ResultCode.BAD_REQUEST,
                where + " 的 aggregate 不支持：" + aggregate + ",可选值 sum（合计）、avg（平均值）或不填");
        }
    }

    private void validateQueryField(Map<String, Object> field, String where) {
        requireText(field, "field", where);
        requireText(field, "label", where);
        String type = optionalText(field, "type");
        if (type != null && !QUERY_FIELD_TYPES.contains(type)) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                where + " 的 type 不支持：" + type + ",可选值 " + QUERY_FIELD_TYPE_HINT);
        }
        if ("dict-select".equals(type)) {
            requireText(field, "dictType", where);
        }
        // 区间控件：conditions 模式只用 field（拆 gte/lte 两条），
        // fieldEnd 仅旧平铺模式需要，因此不再强制；旧配置保留 fieldEnd 仍然生效。
        validateQueryOperator(field, type, where);
        validateQueryOptionOperators(field, where);
        validateKeywordFields(field, type, where);
    }

    /**
     * 下拉选项级操作符 options[].op：让某个选项单独走空值判断（如「手工新增」→ isNull），
     * 其余选项仍按字段级 operator（缺省 eq）。只校验取值在词表内，不限制控件类型。
     */
    private void validateQueryOptionOperators(Map<String, Object> field, String where) {
        Object raw = field.get("options");
        if (!(raw instanceof List<?> options)) {
            return;
        }
        for (Object item : options) {
            if (!(item instanceof Map<?, ?> option)) {
                continue;
            }
            Object op = option.get("op");
            if (op == null) {
                continue;
            }
            if (!(op instanceof String text) || !QUERY_OPERATORS.contains(text)) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    where + " 的选项操作符 op 不支持：" + op
                        + ",可选值 eq、ne、gt、gte、lt、lte、contains、in、isNull、isNotNull");
            }
        }
    }

    /**
     * 关键字匹配字段只允许配在 field=keyword 的输入框上：
     * 配置即事实源——配了什么字段就匹配什么字段，代码只做明确禁止
     * （列不存在/非字符串列/加密未开模糊搜索/不开放列在查询期返回中文 400，
     * 这里只校验结构：数组、非空、上限、字符串项、无重复）。
     */
    private void validateKeywordFields(Map<String, Object> field, String type, String where) {
        Object raw = field.get("keywordFields");
        if (raw == null) {
            return;
        }
        if (!"keyword".equals(optionalText(field, "field"))) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                where + " 的 keywordFields 只能配在 field=keyword 上");
        }
        String controlType = type == null ? "input" : type;
        if (!"input".equals(controlType)) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                where + " 的 keywordFields 只能配在 input 控件上");
        }
        if (!(raw instanceof List<?> fields)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, where + " 的 keywordFields 必须是数组");
        }
        if (fields.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                where + " 的 keywordFields 不能是空数组，匹配全部字段请删掉该键");
        }
        if (fields.size() > MAX_KEYWORD_FIELDS) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                where + " 的 keywordFields 最多 " + MAX_KEYWORD_FIELDS + " 个，当前 " + fields.size() + " 个");
        }
        Set<String> seen = new HashSet<>();
        for (Object item : fields) {
            if (!(item instanceof String text) || text.isBlank()) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    where + " 的 keywordFields 每一项都必须是非空字符串");
            }
            if (!seen.add(text.trim())) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    where + " 的 keywordFields 字段重复：" + text.trim());
            }
        }
    }

    /**
     * 校验查询操作符，并做控件类型组合校验：配置只能决定「怎么比」，
     * 字段本身是否可查仍由后端接口白名单决定（配了不支持的字段运行时会 400）。
     */
    private void validateQueryOperator(Map<String, Object> field, String type, String where) {
        String operator = optionalText(field, "operator");
        if (operator == null) {
            // 缺省 eq，旧配置语义不变
            return;
        }
        if (!QUERY_OPERATORS.contains(operator)) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                where + " 的 operator 不支持：" + operator
                    + ",可选值 eq、ne、gt、gte、lt、lte、contains、in、isNull、isNotNull");
        }
        String controlType = type == null ? "input" : type;
        // 区间控件自身就表达"从…到…"，再配操作符没有意义（引擎也只会按区间发出）
        if ("daterange".equals(controlType) || "datetimerange".equals(controlType)) {
            if (!"eq".equals(operator)) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    where + " 的区间控件只支持 operator=eq");
            }
            return;
        }
        switch (operator) {
            case "in" -> {
                if (!"select".equals(controlType) && !"dict-select".equals(controlType)) {
                    throw new BusinessException(ResultCode.BAD_REQUEST,
                        where + " 的 operator=in 只能配在 select/dict-select 控件上");
                }
            }
            case "contains" -> {
                if (!"input".equals(controlType)) {
                    throw new BusinessException(ResultCode.BAD_REQUEST,
                        where + " 的 operator=contains 只能配在 input 控件上");
                }
            }
            case "gt", "gte", "lt", "lte" -> {
                if (!"date".equals(controlType)) {
                    throw new BusinessException(ResultCode.BAD_REQUEST,
                        where + " 的 operator=" + operator + " 只能配在 date 控件上");
                }
            }
            default -> {
                // eq/ne 与空值判断 isNull/isNotNull 不限制控件类型
            }
        }
    }

    private List<Map<String, Object>> parseArray(String json, String name) {
        try {
            List<Map<String, Object>> list = objectMapper.readValue(json, new TypeReference<>() {
            });
            if (list == null) {
                throw new BusinessException(ResultCode.BAD_REQUEST, name + "必须是 JSON 数组");
            }
            return list;
        } catch (JsonProcessingException exception) {
            throw new BusinessException(ResultCode.BAD_REQUEST, name + " 不是合法的 JSON：" + exception.getOriginalMessage());
        }
    }

    /**
     * 按钮显隐按页面功能授权（2026-12 起）。功能键必须属于本配置关联的菜单页面且处于启用状态，
     * 否则前端 {@code auth.hasFeature(featureKey)} 永远为 false，按钮会静默消失且没人知道原因。
     */
    private void validateFeatureKey(String featureKey, String menuCode, String where) {
        if (menuCode == null || menuCode.isBlank()) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                where + " 使用了功能键 " + featureKey + "，请先给列表配置关联菜单页面");
        }
        SystemMenuEntity page = systemMenuMapper.selectOne(new LambdaQueryWrapper<SystemMenuEntity>()
            .eq(SystemMenuEntity::getMenuCode, menuCode)
            .eq(SystemMenuEntity::getMenuType, MENU_TYPE_PAGE));
        if (page == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                where + " 关联的菜单页面不存在：" + menuCode);
        }
        Long matched = systemFeatureMapper.selectCount(new LambdaQueryWrapper<SystemFeatureEntity>()
            .eq(SystemFeatureEntity::getFeatureKey, featureKey)
            .eq(SystemFeatureEntity::getPageMenuId, page.getId())
            .eq(SystemFeatureEntity::getStatus, CommonStatus.ACTIVE));
        if (matched == null || matched == 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                where + " 的功能键 " + featureKey + " 不属于页面「" + page.getMenuName()
                    + "」或已停用，请先到「页面功能」维护");
        }
    }

    /**
     * 校验按钮配置 JSON 结构:action/label/position 必填、position 与 buttonType 取值合法。
     * actionsJson 为空(null/空白)表示未配置按钮,前端回退插槽模式,不校验。
     */
    private void validateActions(String actionsJson, String menuCode) {
        if (actionsJson == null || actionsJson.isBlank()) {
            return;
        }
        List<Map<String, Object>> actions = parseArray(actionsJson, "按钮配置 actionsJson");
        // 同一自定义菜单分组的显示名必须一致，避免同一 group 在渲染时出现多个叫法
        Map<String, String> groupLabels = new LinkedHashMap<>();
        for (int i = 0; i < actions.size(); i++) {
            Map<String, Object> action = actions.get(i);
            String where = "按钮配置[" + i + "]";
            requireText(action, "action", where);
            requireText(action, "label", where);
            String position = optionalText(action, "position");
            if (position == null || !ACTION_POSITIONS.contains(position)) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    where + " 缺少必填字段 position,可选值 " + ACTION_POSITIONS);
            }
            String buttonType = optionalText(action, "buttonType");
            if (buttonType != null && !ACTION_BUTTON_TYPES.contains(buttonType)) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    where + " 的 buttonType 不支持：" + buttonType + ",可选值 " + ACTION_BUTTON_TYPES);
            }
            String group = optionalText(action, "group");
            if (group != null) {
                if (group.isBlank() || group.length() > ACTION_GROUP_MAX_LENGTH) {
                    throw new BusinessException(ResultCode.BAD_REQUEST,
                        where + " 的 group 必须是非空字符串且不超过 " + ACTION_GROUP_MAX_LENGTH + " 个字符");
                }
            }
            String groupLabel = optionalText(action, "groupLabel");
            if (groupLabel != null) {
                if (groupLabel.isBlank() || groupLabel.length() > ACTION_GROUP_LABEL_MAX_LENGTH) {
                    throw new BusinessException(ResultCode.BAD_REQUEST,
                        where + " 的 groupLabel 必须是非空字符串且不超过 "
                            + ACTION_GROUP_LABEL_MAX_LENGTH + " 个字符");
                }
                if (group == null) {
                    throw new BusinessException(ResultCode.BAD_REQUEST,
                        where + " 配置了 groupLabel,必须同时配置 group");
                }
                if (ACTION_RESERVED_GROUPS.contains(group)) {
                    throw new BusinessException(ResultCode.BAD_REQUEST,
                        where + " 的 group=" + group + " 是内置分区,不需要 groupLabel");
                }
                String existing = groupLabels.putIfAbsent(group, groupLabel);
                if (existing != null && !existing.equals(groupLabel)) {
                    throw new BusinessException(ResultCode.BAD_REQUEST,
                        where + " 的 groupLabel 与同组其它按钮不一致：同组应统一为 " + existing);
                }
            }
            String featureKey = optionalText(action, "featureKey");
            if (featureKey != null) {
                validateFeatureKey(featureKey, menuCode, where);
            }
            String actionType = optionalText(action, "actionType");
            if (actionType != null && !ACTION_TYPES.contains(actionType)) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    where + " 的 actionType 不支持：" + actionType + ",可选值 " + ACTION_TYPES);
            }
            String selectionMode = optionalText(action, "selectionMode");
            if (selectionMode != null && !ACTION_SELECTION_MODES.contains(selectionMode)) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    where + " 的 selectionMode 不支持：" + selectionMode
                        + ",可选值 " + ACTION_SELECTION_MODES);
            }
            validateSeedFromSelection(action.get("seedFromSelection"), where + " 的 seedFromSelection");
            Object formKey = action.get("formKey");
            if (formKey != null && (!(formKey instanceof String text) || text.isBlank())) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    where + " 的 formKey 必须是非空字符串");
            }
            validateActionDialog(action.get("dialog"), where + " 的 dialog");
            validateActionSubmit(action.get("submit"), where + " 的 submit");
            validateActionDetail(action.get("detail"), where + " 的 detail");
            validateRowRule(action.get("visibleWhen"), where + " 的 visibleWhen");
            validateRowRule(action.get("disabledWhen"), where + " 的 disabledWhen");
            validateRowRule(action.get("skipWhen"), where + " 的 skipWhen");
            Object skippedLabel = action.get("skippedLabel");
            if (skippedLabel != null && (!(skippedLabel instanceof String text) || text.isBlank())) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    where + " 的 skippedLabel 必须是非空字符串");
            }
            for (String key : List.of("confirmTitle", "confirmMessage", "successMessage")) {
                Object value = action.get(key);
                if (value != null && (!(value instanceof String text) || text.isBlank())) {
                    throw new BusinessException(ResultCode.BAD_REQUEST,
                        where + " 的 " + key + " 必须是非空字符串");
                }
            }
        }
    }

    /**
     * 校验新增动作的勾选行预填:必须是 JSON 对象，键(表单字段)与值(行字段)都为非空字符串。
     * 空对象等同于不配置，不报错。
     */
    private void validateSeedFromSelection(Object raw, String where) {
        if (raw == null) {
            return;
        }
        if (!(raw instanceof Map<?, ?> seed)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, where + " 必须是 JSON 对象");
        }
        for (Map.Entry<?, ?> entry : seed.entrySet()) {
            if (!(entry.getKey() instanceof String field) || field.isBlank()) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    where + " 的键(表单字段)必须是非空字符串");
            }
            if (!(entry.getValue() instanceof String source) || source.isBlank()) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    where + " 的值(行字段)必须是非空字符串");
            }
        }
    }

    /**
     * 校验动作级弹窗外壳:每个键都必须是对应类型,空字符串不允许。
     * 未配置(null)表示回落到页面级 dialog_json,不是错误。
     */
    private void validateActionDialog(Object raw, String where) {
        if (raw == null) {
            return;
        }
        Map<String, Object> dialog = requireObject(raw, where);
        for (String key : List.of("title", "width", "submitText", "cancelText", "successMessage")) {
            Object value = dialog.get(key);
            if (value != null && (!(value instanceof String text) || text.isBlank())) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    where + "." + key + " 必须是非空字符串");
            }
        }
        Object reloadAfterSubmit = dialog.get("reloadAfterSubmit");
        if (reloadAfterSubmit != null && !(reloadAfterSubmit instanceof Boolean)) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                where + ".reloadAfterSubmit 必须是布尔值 true/false");
        }
    }

    /**
     * 校验动作级提交覆盖:api 必须是站内相对路径、method 在支持列表内、
     * payload 字段策略与 crud_json 同一口径。未配置表示回落到资源默认接口。
     */
    private void validateActionSubmit(Object raw, String where) {
        if (raw == null) {
            return;
        }
        Map<String, Object> submit = requireObject(raw, where);
        Object api = submit.get("api");
        if (api != null) {
            if (!(api instanceof String path) || path.isBlank()) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    where + ".api 必须是非空字符串");
            }
            validateApiPath(path, where + ".api");
        }
        String method = optionalText(submit, "method");
        if (method != null) {
            if (method.isBlank() || !ACTION_SUBMIT_METHODS.contains(method)) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    where + ".method 不支持：" + method + ",可选值 " + ACTION_SUBMIT_METHODS);
            }
        }
        String idsField = optionalText(submit, "idsField");
        if (idsField != null && idsField.isBlank()) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                where + ".idsField 不能为空字符串");
        }
        String fileName = optionalText(submit, "fileName");
        if (fileName != null && fileName.isBlank()) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                where + ".fileName 不能为空字符串");
        }
        Object reloadAfterSubmit = submit.get("reloadAfterSubmit");
        if (reloadAfterSubmit != null && !(reloadAfterSubmit instanceof Boolean)) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                where + ".reloadAfterSubmit 必须是布尔值 true/false");
        }
        validatePayloadRule(submit.get("payload"), where + ".payload");
    }

    /**
     * 校验动作级详情配置 detail:整体为对象,api 必填且必须是站内相对路径。
     * 仅用于编辑弹窗打开前取详情回填;详情按按钮声明,未配置时回落到宿主 loadEditRow / 列表行。
     */
    private void validateActionDetail(Object raw, String where) {
        if (raw == null) {
            return;
        }
        Map<String, Object> detail = requireObject(raw, where);
        Object api = detail.get("api");
        if (!(api instanceof String path) || path.isBlank()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, where + ".api 必须是非空字符串");
        }
        validateApiPath(path, where + ".api");
    }

    /**
     * 校验声明式行规则:field 必填、op 在固定词表内,in/notIn 的 value 必须是数组,
     * eq/ne 必须显式给 value(允许 null)。规则只做白名单比较,不执行任意表达式。
     */
    private void validateRowRule(Object raw, String where) {
        if (raw == null) {
            return;
        }
        Map<String, Object> rule = requireObject(raw, where);
        requireText(rule, "field", where);
        String op = optionalText(rule, "op");
        if (op == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                where + " 缺少必填字段 op,可选值 " + ROW_RULE_OPERATOR_HINT);
        }
        if (!ROW_RULE_OPERATORS.contains(op)) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                where + " 的 op 不支持：" + op + ",可选值 " + ROW_RULE_OPERATOR_HINT);
        }
        if (("in".equals(op) || "notIn".equals(op)) && !(rule.get("value") instanceof List<?>)) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                where + " 的 op=" + op + " 时 value 必须是数组");
        }
        if (("eq".equals(op) || "ne".equals(op)) && !rule.containsKey("value")) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                where + " 的 op=" + op + " 时必须提供 value");
        }
    }

    private void requireText(Map<String, Object> source, String key, String where) {
        Object value = source.get(key);
        if (!(value instanceof String text) || text.isBlank()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, where + " 缺少必填字段 " + key);
        }
    }

    /**
     * 校验弹窗表单配置 form_json 结构:整体为 JSON 对象且 fields 为数组;
     * 每个字段有 field/label/type(type 取值合法)、showOn/disabledOn 只能含 create/edit、
     * type=dict-select 必须带 dictType、type=select 的 options/optionsLoader 二选一。
     * form_json 为空(null/空白)表示未配置表单,不校验。
     */
    private void validateForm(String formJson) {
        if (formJson == null || formJson.isBlank()) {
            return;
        }
        Map<String, Object> form;
        try {
            Object parsed = objectMapper.readValue(formJson, new TypeReference<>() {
            });
            if (!(parsed instanceof Map<?, ?> map)) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "表单配置 formJson 必须是 JSON 对象,如 {\"fields\":[...]}");
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> formMap = (Map<String, Object>) map;
            form = formMap;
        } catch (JsonProcessingException exception) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "表单配置 formJson 不是合法的 JSON:" + exception.getOriginalMessage());
        }
        Object fields = form.get("fields");
        if (!(fields instanceof List<?> list) || list.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "表单配置 formJson 的 fields 必须是非空数组");
        }
        for (int i = 0; i < list.size(); i++) {
            Object item = list.get(i);
            if (!(item instanceof Map<?, ?> itemMap)) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "表单配置 fields[" + i + "] 必须是 JSON 对象");
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> field = (Map<String, Object>) itemMap;
            String where = "表单配置[" + i + "]";
            requireText(field, "field", where);
            requireText(field, "label", where);
            String type = optionalText(field, "type");
            if (type == null || !FORM_FIELD_TYPES.contains(type)) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    where + " 缺少必填字段 type,可选值 " + FORM_FIELD_TYPE_HINT);
            }
            validateModeList(field.get("showOn"), where + " 的 showOn");
            validateModeList(field.get("disabledOn"), where + " 的 disabledOn");
            if ("dict-select".equals(type) && optionalText(field, "dictType") == null) {
                throw new BusinessException(ResultCode.BAD_REQUEST, where + " 的 type=dict-select 时必须提供 dictType");
            }
            if ("select".equals(type) && optionalText(field, "dictType") == null
                && !field.containsKey("options") && optionalText(field, "optionsLoader") == null) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    where + " 的 type=select 必须提供 options/optionsLoader 之一");
            }
        }
    }

    /**
     * 校验页面壳配置 page_json：整体必须是合法的 JSON 对象。
     * 字段未配置/配置为空(null/空白)表示未配置壳,前端回退默认壳,不校验。
     *
     * <p>其中 {@code defaultSort} 是页面默认排序，支持单个对象（旧）与数组（新，可多列）：
     * 保存时就做结构校验并与列配置交叉校验，每一项都只能选 {@code columns_json} 里
     * {@code sortable=true} 的列，且同一字段不能重复（重复会让后一行覆盖前一行）。
     * 这样配置不能凭空造出排序列，前端表头的排序箭头也一定落在真实可点的列上；
     * 该列是否在接口排序白名单内仍由运行时 {@code PageSortSupport} 校验
     * （配错时取数返回中文 400，报错会列出可选字段）。</p>
     *
     * <p>{@code selectable} 是表格左侧多选勾选框的开关，只接受布尔值：
     * 写成字符串 "true"/数字 1 会让前端解析成关闭，属于"配了不生效"的静默错误，保存时直接拒绝。</p>
     */
    private void validatePageShell(String pageJson, String columnsJson) {
        if (pageJson == null || pageJson.isBlank()) {
            return;
        }
        Map<String, Object> page = parseObject(pageJson, "页面壳配置 pageJson");
        Object rawSelectable = page.get("selectable");
        if (rawSelectable != null && !(rawSelectable instanceof Boolean)) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "页面壳配置 pageJson 的 selectable 必须是布尔值 true/false,当前值：" + rawSelectable);
        }
        Object rawPaged = page.get("paged");
        if (rawPaged != null && !(rawPaged instanceof Boolean)) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "页面壳配置 pageJson 的 paged 必须是布尔值 true/false,当前值：" + rawPaged);
        }
        Object rawTree = page.get("tree");
        if (rawTree != null && !(rawTree instanceof Boolean)) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "页面壳配置 pageJson 的 tree 必须是布尔值 true/false,当前值：" + rawTree);
        }
        Object rawExpandAll = page.get("defaultExpandAll");
        if (rawExpandAll != null && !(rawExpandAll instanceof Boolean)) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "页面壳配置 pageJson 的 defaultExpandAll 必须是布尔值 true/false,当前值：" + rawExpandAll);
        }
        Object rawChildrenField = page.get("childrenField");
        if (rawChildrenField != null
            && (!(rawChildrenField instanceof String text) || text.isBlank())) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "页面壳配置 pageJson 的 childrenField 必须是非空字符串");
        }
        if (Boolean.TRUE.equals(rawTree) && !Boolean.FALSE.equals(rawPaged)) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "页面壳配置 pageJson 开启 tree=true 时必须同时配置 paged=false（树表固定全量取数）");
        }
        for (String key : List.of("rowKey", "displayField")) {
            Object value = page.get(key);
            if (value != null && (!(value instanceof String text) || text.isBlank())) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "页面壳配置 pageJson 的 " + key + " 必须是非空字符串");
            }
        }
        validateRowRule(page.get("selectableWhen"), "页面壳配置 pageJson 的 selectableWhen");
        Object rawSort = page.get("defaultSort");
        if (rawSort == null) {
            return;
        }
        List<Map<?, ?>> sortItems = new ArrayList<>();
        if (rawSort instanceof Map<?, ?> single) {
            sortItems.add(single);
        } else if (rawSort instanceof List<?> list) {
            if (list.isEmpty()) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "页面壳配置 pageJson 的 defaultSort 不能是空数组,不配排序请删掉该键");
            }
            if (list.size() > MAX_PAGE_SORT_COLUMNS) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "页面壳配置 pageJson 的 defaultSort 最多 " + MAX_PAGE_SORT_COLUMNS
                        + " 列,当前 " + list.size() + " 列");
            }
            for (int i = 0; i < list.size(); i++) {
                Object item = list.get(i);
                if (!(item instanceof Map<?, ?> map)) {
                    throw new BusinessException(ResultCode.BAD_REQUEST,
                        "页面壳配置 pageJson 的 defaultSort[" + i + "] 必须是 JSON 对象");
                }
                sortItems.add(map);
            }
        } else {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "页面壳配置 pageJson 的 defaultSort 必须是 JSON 对象或数组,"
                    + "如 {\"field\":\"createdAt\",\"order\":\"desc\"}");
        }

        List<String> sortableProps = parseArray(columnsJson, "列配置 columnsJson").stream()
            .filter(column -> Boolean.TRUE.equals(column.get("sortable")))
            .map(column -> column.get("prop"))
            .filter(String.class::isInstance)
            .map(String.class::cast)
            .filter(prop -> !prop.isBlank())
            .toList();
        Set<String> fields = new HashSet<>();
        for (int i = 0; i < sortItems.size(); i++) {
            Map<?, ?> item = sortItems.get(i);
            String where = sortItems.size() > 1
                ? "页面壳配置 pageJson 的 defaultSort[" + i + "]"
                : "页面壳配置 pageJson 的 defaultSort";
            Object rawField = item.get("field");
            if (!(rawField instanceof String field) || field.isBlank()) {
                throw new BusinessException(ResultCode.BAD_REQUEST, where + ".field 不能为空");
            }
            String trimmed = field.trim();
            if (!fields.add(trimmed)) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "页面壳配置 pageJson 的 defaultSort 排序字段重复：" + trimmed);
            }
            Object rawOrder = item.get("order");
            if (rawOrder != null) {
                if (!(rawOrder instanceof String order) || order.isBlank()) {
                    throw new BusinessException(ResultCode.BAD_REQUEST, where + ".order 不能为空字符串");
                }
                if (!"asc".equalsIgnoreCase(order) && !"desc".equalsIgnoreCase(order)) {
                    throw new BusinessException(ResultCode.BAD_REQUEST,
                        where + ".order 只支持 asc 或 desc,当前值：" + order);
                }
            }
            if (!sortableProps.contains(trimmed)) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    where + ".field 必须是列配置里 sortable=true 的列：" + trimmed + ",可选值："
                        + (sortableProps.isEmpty()
                            ? "无(请先在表格列里开启 sortable)"
                            : String.join("、", sortableProps))
                        + ";该字段还必须在后端接口的排序白名单内,否则列表取数仍会返回 400");
            }
        }
    }

    /**
     * 校验弹窗壳配置 dialog_json:整体必须是合法的 JSON 对象。
     * 为空(null/空白)表示未配置弹窗壳,前端回退默认弹窗,不校验。
     */
    private void validateDialogShell(String dialogJson) {
        if (dialogJson == null || dialogJson.isBlank()) {
            return;
        }
        Map<String, Object> dialog = parseObject(dialogJson, "弹窗壳配置 dialogJson");
        Object formKey = dialog.get("formKey");
        if (formKey != null && (!(formKey instanceof String text) || text.isBlank())) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "弹窗壳配置 dialogJson 的 formKey 必须是非空字符串");
        }
    }

    /**
     * 校验通用 CRUD 配置 crud_json:整体必须是 JSON 对象。
     * api 只支持 rest 约定,base/端点 path 必须是以 / 开头的站内相对路径;
     * payload 的 fields/trim/emptyToNull 必须是非空字符串数组。
     * 为空(null/空白)表示该资源仍由宿主代码接管 CRUD,不校验。
     */
    private void validateCrud(String crudJson) {
        if (crudJson == null || crudJson.isBlank()) {
            return;
        }
        Map<String, Object> crud = parseObject(crudJson, "通用 CRUD 配置 crudJson");
        Object rawApi = crud.get("api");
        if (rawApi != null) {
            Map<String, Object> api = requireObject(rawApi, "通用 CRUD 配置 crudJson.api");
            String mode = optionalText(api, "mode");
            if (mode != null && !CRUD_API_MODE_REST.equals(mode)) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "通用 CRUD 配置 crudJson.api.mode 只支持 rest,当前值：" + mode);
            }
            String base = optionalText(api, "base");
            if (base != null) {
                validateApiPath(base, "通用 CRUD 配置 crudJson.api.base");
            }
            String idField = optionalText(api, "idField");
            if (idField != null && idField.isBlank()) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "通用 CRUD 配置 crudJson.api.idField 不能为空字符串");
            }
            validateCrudEndpoint(api.get("create"), "crudJson.api.create");
            validateCrudEndpoint(api.get("update"), "crudJson.api.update");
            validateCrudEndpoint(api.get("delete"), "crudJson.api.delete");
            validateCrudEndpoint(api.get("batchDelete"), "crudJson.api.batchDelete");
            validateCrudStatus(api.get("status"));
        }
        Object rawPayload = crud.get("payload");
        if (rawPayload != null) {
            Map<String, Object> payload = requireObject(rawPayload, "通用 CRUD 配置 crudJson.payload");
            validatePayloadRule(payload.get("create"), "crudJson.payload.create");
            validatePayloadRule(payload.get("update"), "crudJson.payload.update");
        }
    }

    private void validateCrudEndpoint(Object raw, String where) {
        if (raw == null) {
            return;
        }
        Map<String, Object> endpoint = requireObject(raw, "通用 CRUD 配置 " + where);
        String path = optionalText(endpoint, "path");
        if (path != null) {
            validateApiPath(path, "通用 CRUD 配置 " + where + ".path");
        }
        String idsField = optionalText(endpoint, "idsField");
        if (idsField != null && idsField.isBlank()) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "通用 CRUD 配置 " + where + ".idsField 不能为空字符串");
        }
    }

    /**
     * 校验启停接口配置:path 同样是站内相对路径,method 只认 PUT/POST,
     * field/activeValue/inactiveValue 要么不配,配了就不能是空串。
     * 不配 status 表示该资源没有启停动作,不报错。
     */
    private void validateCrudStatus(Object raw) {
        if (raw == null) {
            return;
        }
        String where = "通用 CRUD 配置 crudJson.api.status";
        Map<String, Object> status = requireObject(raw, where);
        String path = optionalText(status, "path");
        if (path != null) {
            validateApiPath(path, where + ".path");
        }
        String method = optionalText(status, "method");
        if (method != null && !method.isBlank()
            && !"PUT".equalsIgnoreCase(method) && !"POST".equalsIgnoreCase(method)) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                where + ".method 只支持 PUT 或 POST,当前值：" + method);
        }
        for (String key : List.of("field", "activeValue", "inactiveValue")) {
            String value = optionalText(status, key);
            if (value != null && value.isBlank()) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    where + "." + key + " 不能为空字符串");
            }
        }
    }

    private void validatePayloadRule(Object raw, String where) {
        if (raw == null) {
            return;
        }
        Map<String, Object> rule = requireObject(raw, "通用 CRUD 配置 " + where);
        validateStringList(rule.get("fields"), "通用 CRUD 配置 " + where + ".fields");
        validateStringList(rule.get("trim"), "通用 CRUD 配置 " + where + ".trim");
        validateStringList(rule.get("emptyToNull"), "通用 CRUD 配置 " + where + ".emptyToNull");
    }

    private void validateStringList(Object raw, String where) {
        if (raw == null) {
            return;
        }
        if (!(raw instanceof List<?> list)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, where + " 必须是数组");
        }
        for (Object item : list) {
            if (!(item instanceof String text) || text.isBlank()) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    where + " 每一项都必须是非空字符串");
            }
        }
    }

    /** API 路径必须是站内相对路径,禁止协议、上跳、查询串与锚点 */
    private void validateApiPath(String path, String where) {
        if (!path.startsWith("/") || path.contains("://") || path.contains("..")
            || path.contains("?") || path.contains("#")) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                where + " 必须是以 / 开头的站内相对路径,且不能包含 ..、协议、查询串或锚点");
        }
    }

    /** JSON 对象读取:非对象直接按配置错误拒绝,避免前端拿到半截配置 */
    private Map<String, Object> requireObject(Object raw, String where) {
        if (!(raw instanceof Map<?, ?> map)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, where + " 必须是 JSON 对象");
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> result = (Map<String, Object>) map;
        return result;
    }

    private Map<String, Object> parseObject(String json, String name) {
        try {
            Object parsed = objectMapper.readValue(json, new TypeReference<>() {
            });
            if (!(parsed instanceof Map<?, ?> map)) {
                throw new BusinessException(ResultCode.BAD_REQUEST, name + " 必须是 JSON 对象,如 {\"title\":\"系统参数\"}");
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> mapValue = (Map<String, Object>) map;
            return mapValue;
        } catch (JsonProcessingException exception) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                name + " 不是合法的 JSON:" + exception.getOriginalMessage());
        }
    }

    private void validateModeList(Object value, String where) {
        if (value == null) {
            return;
        }
        if (!(value instanceof List<?> list)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, where + " 必须是数组,如 [\"create\"]");
        }
        for (Object item : list) {
            if (!(item instanceof String mode) || !FORM_MODES.contains(mode)) {
                throw new BusinessException(ResultCode.BAD_REQUEST, where + " 只能包含 create/edit");
            }
        }
    }

    private String optionalText(Map<String, Object> source, String key) {
        Object value = source.get(key);
        return value instanceof String text ? text : null;
    }

    private ListConfigView toView(ListConfigEntity entity) {
        return new ListConfigView(
            entity.getId(),
            entity.getResourceCode(),
            entity.getResourceName(),
            entity.getMenuCode(),
            entity.getEndpoint(),
            entity.getQueryTable(),
            entity.getDataScopeResourceKey(),
            entity.getQueryMetaJson(),
            entity.getPageSize(),
            entity.getColumnsJson(),
            entity.getQueryJson(),
            entity.getActionsJson(),
            entity.getFormJson(),
            entity.getPageJson(),
            entity.getDialogJson(),
            entity.getCrudJson(),
            entity.getStatus(),
            entity.getRemark()
        );
    }
}
