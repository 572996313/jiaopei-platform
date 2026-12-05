package com.cornerstone.core.common.model;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.model.QueryConditionSupport.FieldSpec;
import com.cornerstone.core.common.model.QueryConditionSupport.ValueType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * 由实体字段上的 {@link QueryField} 注解推导出的分页查询定义。
 *
 * <p>服务端只声明一次能力（注解写在实体上），Service 里不再维护排序/条件白名单，也不再手拼
 * if 链：</p>
 *
 * <pre>{@code
 * private static final QueryDefinition<OperLogEntity> QUERY =
 *     QueryDefinition.of(OperLogEntity.class);
 *
 * QueryWrapper<OperLogEntity> wrapper = QUERY.newWrapper();
 * QUERY.apply(wrapper, query); // conditions + 排序 + 默认序，一次完成
 * }</pre>
 *
 * <p>默认序的优先级：客户端 {@code sortField} &gt; 列表配置 {@code page_json.defaultSort}
 * （前端显式下发，后端只按白名单校验）&gt; 实体上的 {@link QueryField#defaultSort()}
 * &gt; 框架回退（{@code createdAt DESC}，无该字段时主键 DESC）。非创建时间倒序的实体
 * 在字段上声明注解即可，不必再在 Service 里写 {@code defaultSort(...)}。</p>
 *
 * <p>列名只来自实体元数据（{@code @TableId}/{@code @TableField}/驼峰转下划线），
 * 客户端传入的字段名只作为白名单的键，绝不拼进 SQL。机构/校区等强制范围由 Service
 * 先应用，再用 {@link #column(String)} 取列名——未注解的字段也能取到列名，
 * 因此守卫不需要为了拿列名而把机构/校区暴露成可查询字段。</p>
 *
 * <p>定义按实体类缓存（字段元数据运行期不变），{@link #defaultSort}/{@link #stableSort}
 * 返回派生副本，不会污染共享缓存。</p>
 */
public final class QueryDefinition<T> {

    private static final ConcurrentMap<Class<?>, QueryDefinition<?>> CACHE = new ConcurrentHashMap<>();

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** 关键字最多匹配 20 个字段：再多基本是配置错误，OR 链路也会变得不可控 */
    private static final int MAX_KEYWORD_FIELDS = 20;

    /** 聚合统计最多几项：再多基本是配置错误，表格底栏也放不下 */
    private static final int MAX_AGGREGATES = 10;

    /** 聚合方式词表：合计/平均值 */
    private static final Set<String> AGGREGATE_OPS = Set.of("sum", "avg");

    /** 聚合统计原文长度上限：正常只有几项，超长基本是误用 */
    private static final int MAX_AGGREGATE_JSON_LENGTH = 2048;

    private final Class<T> entityType;
    /** 全部持久化属性 → 列名（含未注解字段，供守卫/默认排序取列名） */
    private final Map<String, String> allColumns;
    /** 前端字段名 → 元数据（conditions 协议用） */
    private final Map<String, FieldMeta> byRequestName;
    private final Map<String, FieldSpec<T>> conditionSpecs;
    private final Map<String, String> sortableColumns;
    /** 参与缺省关键字模糊搜索的字段（前端字段名 → 列名），来自 @QueryField(keyword=true) */
    private final Map<String, String> keywordColumns;
    /** 主键列（表无 @TableId 时为 null），作为动态排序的稳定兜底列 */
    private final String idColumn;
    /** 默认序（有序多列）与稳定列只在派生副本上赋值，缓存的基实例保持构建期推导值 */
    private List<SortKey> defaultSorts;
    private String stableColumn;

    private QueryDefinition(Class<T> entityType,
                            Map<String, String> allColumns,
                            Map<String, FieldMeta> byRequestName,
                            Map<String, FieldSpec<T>> conditionSpecs,
                            Map<String, String> sortableColumns,
                            Map<String, String> keywordColumns,
                            String idColumn,
                            List<SortKey> defaultSorts) {
        this.entityType = entityType;
        this.allColumns = Collections.unmodifiableMap(allColumns);
        this.byRequestName = Collections.unmodifiableMap(byRequestName);
        this.conditionSpecs = Collections.unmodifiableMap(conditionSpecs);
        this.sortableColumns = Collections.unmodifiableMap(sortableColumns);
        this.keywordColumns = Collections.unmodifiableMap(keywordColumns);
        this.idColumn = idColumn;
        this.defaultSorts = defaultSorts;
        this.stableColumn = idColumn;
    }

    private QueryDefinition(QueryDefinition<T> source) {
        this.entityType = source.entityType;
        this.allColumns = source.allColumns;
        this.byRequestName = source.byRequestName;
        this.conditionSpecs = source.conditionSpecs;
        this.sortableColumns = source.sortableColumns;
        this.keywordColumns = source.keywordColumns;
        this.idColumn = source.idColumn;
        this.defaultSorts = source.defaultSorts;
        this.stableColumn = source.stableColumn;
    }

    /**
     * 取实体对应的查询定义；同一实体只扫描一次字段。
     *
     * <p>注解写错（未知操作符、无法推断类型、contains 配在非字符串列等）在首次构建时
     * 抛 {@link IllegalStateException}，属于服务端配置错误，不是客户端 400。</p>
     */
    @SuppressWarnings("unchecked")
    public static <T> QueryDefinition<T> of(Class<T> entityType) {
        return (QueryDefinition<T>) CACHE.computeIfAbsent(entityType, key -> build(entityType));
    }

    /**
     * 显式声明客户端的默认序，优先级高于实体上的 {@link QueryField#defaultSort()} 与框架回退。
     * 属性名取 Java 字段名；一般不需要再调用——注解或框架回退已经覆盖了绝大多数场景。
     *
     * <p>语义是「替换整组默认序」，不是追加：链式调用 {@link #defaultSorts} 后再调本方法，
     * 默认序会退化成这一列。</p>
     */
    public QueryDefinition<T> defaultSort(String property, boolean ascending) {
        return defaultSorts(new SortKey(property, ascending));
    }

    /**
     * 显式声明多列默认序，按传入顺序生成 ORDER BY，替换整组默认序。
     *
     * <p>用于单列注解表达不了的场景，例如「同一学员内主联系人排前」：
     * {@code defaultSorts(new SortKey("studentId", true), new SortKey("isPrimary", false))}。
     * 列名同样只来自实体元数据，属性不存在时启动/首次使用即抛错。</p>
     *
     * <p>稳定列（通常是主键）若已出现在默认序里不会重复追加，避免 ORDER BY 出现两遍同名列。</p>
     */
    public QueryDefinition<T> defaultSorts(SortKey... keys) {
        if (keys == null || keys.length == 0) {
            throw new IllegalStateException("实体 " + entityType.getSimpleName()
                + " 的默认排序不能为空，至少声明一列");
        }
        List<SortKey> resolved = new ArrayList<>(keys.length);
        for (SortKey key : keys) {
            if (key == null) {
                throw new IllegalStateException("实体 " + entityType.getSimpleName()
                    + " 的默认排序不能包含空项");
            }
            // 提前解析一次列名：属性写错时在声明处就失败，而不是等到第一次查询
            requireColumn(key.property());
            resolved.add(key);
        }
        QueryDefinition<T> copy = new QueryDefinition<>(this);
        copy.defaultSorts = List.copyOf(resolved);
        return copy;
    }

    /** 声明排序的稳定兜底列（通常是主键）；不声明时用 {@code @TableId} 列 */
    public QueryDefinition<T> stableSort(String property) {
        QueryDefinition<T> copy = new QueryDefinition<>(this);
        copy.stableColumn = requireColumn(property);
        return copy;
    }

    /**
     * 一列默认排序。
     *
     * @param property  实体属性名（不是列名），由定义推导列名
     * @param ascending true 升序，false 降序
     */
    public record SortKey(String property, boolean ascending) {
    }

    /**
     * 已校验的一项聚合统计。
     *
     * @param field  客户端请求的实体属性名(响应里用这个键返回结果)
     * @param op     统计方式:sum / avg
     * @param column 实体元数据推导出的列名(客户端字符串绝不进 SQL)
     * @param alias  结果列别名,按请求下标生成({@code agg_0}/{@code agg_1}…)
     */
    public record AggregateSpec(String field, String op, String column, String alias) {
    }

    /** 新建字符串列 wrapper：条件与排序列都来自注解推导，不接受客户端列名 */
    public QueryWrapper<T> newWrapper() {
        return new QueryWrapper<>();
    }

    /**
     * 应用客户端 conditions 与排序；客户端未传 sortField 时落到默认序。
     */
    public void apply(QueryWrapper<T> wrapper, PageQuery query) {
        QueryConditionSupport.apply(wrapper, query.getConditions(), conditionSpecs);
        if (PageSortSupport.apply(wrapper, query, sortableColumns, stableColumn)) {
            return;
        }
        if (defaultSorts.isEmpty()) {
            return;
        }
        Set<String> appliedColumns = new LinkedHashSet<>();
        for (SortKey key : defaultSorts) {
            String column = requireColumn(key.property());
            wrapper.orderBy(true, key.ascending(), column);
            appliedColumns.add(column);
        }
        // 稳定列已在默认序里时不再追加，避免同一列在 ORDER BY 出现两次
        if (stableColumn != null && !appliedColumns.contains(stableColumn)) {
            wrapper.orderBy(true, true, stableColumn);
        }
    }

    /**
     * 应用关键字模糊搜索：默认匹配实体上所有 {@code @QueryField(keyword=true)} 的字段，
     * 客户端可用 {@code keywordFields}（JSON 数组字符串）收窄到其中若干字段。
     *
     * <p>配置只能从服务端声明的候选集里选，字段名不会拼进 SQL；候选集为空或关键字为空时
     * 不追加任何条件。未知字段、空数组、重复字段一律中文 400，并把可选值列出来。</p>
     *
     * @return true 表示已追加 OR LIKE 条件；false 表示没有关键字或本实体未声明候选字段
     */
    public boolean applyKeyword(QueryWrapper<T> wrapper, String keyword, String keywordFieldsJson) {
        if (keyword == null || keyword.isBlank() || keywordColumns.isEmpty()) {
            return false;
        }
        Map<String, String> selected = selectKeywordColumns(keywordFieldsJson);
        if (selected.isEmpty()) {
            return false;
        }
        // 与 conditions 的 contains 同一口径：先转义通配符，再交给 MP 的 like 包 %…%
        String escaped = QueryConditionSupport.escapeLike(keyword.trim());
        wrapper.and(w -> {
            boolean first = true;
            for (String column : selected.values()) {
                if (first) {
                    w.like(column, escaped);
                    first = false;
                } else {
                    w.or().like(column, escaped);
                }
            }
        });
        return true;
    }

    /** 解析并校验客户端传入的关键字字段子集；null 表示未传，使用全部候选字段 */
    private Map<String, String> selectKeywordColumns(String keywordFieldsJson) {
        if (keywordFieldsJson == null || keywordFieldsJson.isBlank()) {
            return keywordColumns;
        }
        List<String> requested = parseKeywordFields(keywordFieldsJson);
        Map<String, String> selected = new LinkedHashMap<>();
        for (String field : requested) {
            String column = keywordColumns.get(field);
            if (column == null) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "不支持的关键字匹配字段：" + field + "，可选值："
                        + String.join("、", new TreeSet<>(keywordColumns.keySet())));
            }
            selected.put(field, column);
        }
        return selected;
    }

    private List<String> parseKeywordFields(String json) {
        JsonNode array;
        try {
            array = MAPPER.readTree(json);
        } catch (Exception exception) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "关键字匹配字段不是合法的 JSON：" + exception.getMessage());
        }
        if (array == null || !array.isArray()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "关键字匹配字段必须是 JSON 数组");
        }
        if (array.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "关键字匹配字段不能为空数组，不限制请删掉该参数");
        }
        if (array.size() > MAX_KEYWORD_FIELDS) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "关键字匹配字段最多 " + MAX_KEYWORD_FIELDS + " 个，当前 " + array.size() + " 个");
        }
        List<String> fields = new ArrayList<>(array.size());
        Set<String> seen = new LinkedHashSet<>();
        for (JsonNode item : array) {
            if (item == null || !item.isTextual() || item.asText().isBlank()) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "关键字匹配字段必须是字段名字符串");
            }
            String field = item.asText().trim();
            if (!seen.add(field)) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "关键字匹配字段重复：" + field);
            }
            fields.add(field);
        }
        return fields;
    }

    /**
     * 解析客户端传入的聚合统计请求（JSON 数组字符串），校验字段与统计方式并生成结果别名。
     *
     * <p>字段只接受实体属性名，列名从实体元数据取（{@link #allColumns}），客户端字符串不进 SQL；
     * 结果列别名按请求下标生成（{@code agg_0}/{@code agg_1}…），避免用客户端字段名做别名。
     * 统计范围由调用方决定（本类只负责拼 SELECT 片段），通常是与分页查询同一套 WHERE。</p>
     *
     * @param aggregatesJson 客户端传入的 JSON 字符串，null/空白表示不统计
     * @return 按请求顺序排列的聚合规格；空列表表示不统计
     */
    public List<AggregateSpec> parseAggregates(String aggregatesJson) {
        if (aggregatesJson == null || aggregatesJson.isBlank()) {
            return List.of();
        }
        if (aggregatesJson.length() > MAX_AGGREGATE_JSON_LENGTH) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "聚合统计参数过长，最多 " + MAX_AGGREGATE_JSON_LENGTH + " 个字符");
        }
        JsonNode array = parseAggregateArray(aggregatesJson);
        if (array.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "聚合统计不能为空数组，不统计请删掉该参数");
        }
        if (array.size() > MAX_AGGREGATES) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "聚合统计最多 " + MAX_AGGREGATES + " 项，当前 " + array.size() + " 项");
        }
        List<AggregateSpec> specs = new ArrayList<>(array.size());
        Set<String> seen = new LinkedHashSet<>();
        for (int index = 0; index < array.size(); index++) {
            JsonNode item = array.get(index);
            if (item == null || !item.isObject()) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "聚合统计的每一项必须是对象");
            }
            String field = aggregateText(item.get("field"));
            if (field == null) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "聚合统计缺少 field");
            }
            if (!seen.add(field)) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "聚合统计字段重复：" + field + "，一列只能选一种统计方式");
            }
            String op = aggregateText(item.get("op"));
            op = op == null ? "sum" : op.toLowerCase(Locale.ROOT);
            if (!AGGREGATE_OPS.contains(op)) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "不支持的统计方式：" + op + "，可选值 sum（合计）、avg（平均值）");
            }
            // 列名只来自实体元数据；字段配错说明配置人员写错了属性名，按客户端错误返回中文 400
            String column = allColumns.get(field);
            if (column == null) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "不支持的统计字段：" + field + "，可选值："
                        + String.join("、", new TreeSet<>(allColumns.keySet())));
            }
            specs.add(new AggregateSpec(field, op, column, "agg_" + index));
        }
        return specs;
    }

    /**
     * 把聚合统计拼成 SELECT 片段（{@code SUM(col) AS agg_0, AVG(col) AS agg_1}）。
     *
     * <p>调用方须先在同一个 wrapper 上应用与分页查询一致的 WHERE（机构/校区守卫与
     * conditions 都要带上），但不要带排序与分页——本方法只负责列，不含条件。</p>
     *
     * @param wrapper 聚合查询用的 wrapper，本方法会调用 {@link QueryWrapper#select(String...)}
     * @param specs   {@link #parseAggregates} 的返回值
     * @return true 表示已追加 SELECT 片段；false 表示没有聚合项（调用方应跳过这条 SQL）
     */
    public boolean applyAggregates(QueryWrapper<T> wrapper, List<AggregateSpec> specs) {
        if (specs == null || specs.isEmpty()) {
            return false;
        }
        String[] fragments = new String[specs.size()];
        for (int index = 0; index < specs.size(); index++) {
            AggregateSpec spec = specs.get(index);
            // op 已在 parseAggregates 校验过词表，列名来自实体元数据，别名由服务端生成
            fragments[index] = spec.op().toUpperCase(Locale.ROOT) + "(" + spec.column() + ") AS " + spec.alias();
        }
        wrapper.select(fragments);
        return true;
    }

    private JsonNode parseAggregateArray(String json) {
        try {
            JsonNode node = MAPPER.readTree(json);
            if (node == null || !node.isArray()) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "聚合统计必须是 JSON 数组");
            }
            return node;
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "聚合统计不是合法的 JSON：" + exception.getMessage());
        }
    }

    private static String aggregateText(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        String value = node.asText();
        return value == null || value.isBlank() ? null : value.trim();
    }

    /**
     * 取属性对应的列名，供机构/校区等强制范围条件使用。
     * 未声明的属性直接抛错，避免守卫条件写错列名后静默放宽范围。
     */
    public String column(String propertyOrName) {
        String column = allColumns.get(propertyOrName);
        if (column == null) {
            FieldMeta meta = byRequestName.get(propertyOrName);
            column = meta == null ? null : meta.column();
        }
        if (column == null) {
            throw new IllegalStateException(
                "实体 " + entityType.getSimpleName() + " 未声明字段：" + propertyOrName);
        }
        return column;
    }

    /** 可查询字段（前端字段名 → 规格），供列表配置能力接口与测试读取 */
    public Map<String, FieldSpec<T>> conditionSpecs() {
        return conditionSpecs;
    }

    /** 可排序字段（前端字段名 → 列名），供列表配置能力接口与测试读取 */
    public Map<String, String> sortableColumns() {
        return sortableColumns;
    }

    /** 可参与关键字模糊搜索的字段（前端字段名 → 列名），供能力接口与测试读取 */
    public Map<String, String> keywordColumns() {
        return keywordColumns;
    }

    public Class<T> entityType() {
        return entityType;
    }

    private String requireColumn(String property) {
        String column = allColumns.get(property);
        if (column == null) {
            throw new IllegalStateException(
                "实体 " + entityType.getSimpleName() + " 未声明字段：" + property);
        }
        return column;
    }

    private static <T> QueryDefinition<T> build(Class<T> entityType) {
        Map<String, String> allColumns = new LinkedHashMap<>();
        Map<String, FieldMeta> byRequestName = new LinkedHashMap<>();
        Map<String, FieldSpec<T>> conditionSpecs = new LinkedHashMap<>();
        Map<String, String> sortableColumns = new LinkedHashMap<>();
        Map<String, String> keywordColumns = new LinkedHashMap<>();
        String idColumn = null;
        List<SortKey> defaultSorts = new ArrayList<>();
        String defaultSortField = null;

        for (Class<?> current = entityType; current != null && current != Object.class;
             current = current.getSuperclass()) {
            for (Field field : current.getDeclaredFields()) {
                int modifiers = field.getModifiers();
                if (Modifier.isStatic(modifiers) || Modifier.isTransient(modifiers) || field.isSynthetic()) {
                    continue;
                }
                TableField tableField = field.getAnnotation(TableField.class);
                if (tableField != null && !tableField.exist()) {
                    continue;
                }
                String column = resolveColumn(field);
                allColumns.putIfAbsent(field.getName(), column);
                TableId tableId = field.getAnnotation(TableId.class);
                if (idColumn == null && (tableId != null || "id".equals(field.getName()))) {
                    idColumn = column;
                }
                QueryField annotation = field.getAnnotation(QueryField.class);
                if (annotation == null) {
                    continue;
                }
                ValueType valueType = resolveValueType(annotation, field);
                Set<String> operators = resolveOperators(entityType, field, annotation);
                validateOperators(entityType, field, operators, valueType);
                if (annotation.defaultSort() != QueryField.SortOrder.NONE) {
                    if (defaultSortField != null) {
                        throw new IllegalStateException("实体 " + entityType.getSimpleName()
                            + " 只能声明一个默认排序字段：" + defaultSortField + " 与 " + field.getName());
                    }
                    if (!annotation.sortable()) {
                        throw new IllegalStateException("实体 " + entityType.getSimpleName() + " 字段 "
                            + field.getName() + " 声明了默认排序，但 sortable=false");
                    }
                    defaultSortField = field.getName();
                    defaultSorts.add(new SortKey(field.getName(),
                        annotation.defaultSort() == QueryField.SortOrder.ASC));
                }
                FieldMeta meta = new FieldMeta(field.getName(), column, valueType, operators,
                    annotation.sortable());
                String requestName = annotation.value().isBlank() ? field.getName() : annotation.value();
                if (byRequestName.putIfAbsent(requestName, meta) != null) {
                    throw new IllegalStateException("实体 " + entityType.getSimpleName()
                        + " 的查询字段名重复：" + requestName);
                }
                conditionSpecs.put(requestName,
                    FieldSpec.column(column, valueType, operators.toArray(String[]::new)));
                if (annotation.sortable()) {
                    sortableColumns.put(requestName, column);
                }
                if (annotation.keyword()) {
                    // 关键字靠 LIKE 实现，没有 contains 的字段标 keyword=true 属于配置错误
                    if (!operators.contains("contains")) {
                        throw new IllegalStateException("实体 " + entityType.getSimpleName() + " 字段 "
                            + field.getName() + " 标记了 keyword=true，但操作符不含 contains");
                    }
                    keywordColumns.put(requestName, column);
                }
            }
        }
        // 没有显式声明时统一按创建时间倒序：绝大多数列表"新在前"，
        // 没有 createdAt 的表（关系表、视图）退回主键倒序，至少保证翻页顺序稳定。
        if (defaultSorts.isEmpty()) {
            if (allColumns.containsKey("createdAt")) {
                defaultSorts.add(new SortKey("createdAt", false));
            } else if (idColumn != null) {
                defaultSorts.add(new SortKey("id", false));
            }
        }
        return new QueryDefinition<>(entityType, allColumns, byRequestName, conditionSpecs,
            sortableColumns, keywordColumns, idColumn, List.copyOf(defaultSorts));
    }

    /**
     * 解析字段允许的操作符：{@code preset} 与 {@code ops} 只能二选一，都没配时按 {@code eq}。
     * 同时声明属于服务端配置错误，启动期直接失败，避免两套组合悄悄叠加。
     */
    private static Set<String> resolveOperators(Class<?> entityType, Field field, QueryField annotation) {
        QueryField.OpsPreset preset = annotation.preset();
        String[] declared = annotation.ops();
        if (preset != QueryField.OpsPreset.NONE && declared.length > 0) {
            throw new IllegalStateException("实体 " + entityType.getSimpleName() + " 字段 "
                + field.getName() + " 的 preset 与 ops 只能二选一");
        }
        if (preset != QueryField.OpsPreset.NONE) {
            return normalizeOperators(preset.operators());
        }
        if (declared.length > 0) {
            return normalizeOperators(declared);
        }
        return Set.of("eq");
    }

    private static Set<String> normalizeOperators(String[] declared) {
        Set<String> normalized = new LinkedHashSet<>();
        for (String operator : declared) {
            normalized.add(operator.trim().toLowerCase(Locale.ROOT));
        }
        return normalized;
    }

    private static void validateOperators(Class<?> entityType, Field field, Set<String> operators,
                                          ValueType valueType) {
        String where = "实体 " + entityType.getSimpleName() + " 字段 " + field.getName();
        if (operators.isEmpty()) {
            throw new IllegalStateException(where + " 至少要声明一种查询方式");
        }
        for (String operator : operators) {
            if (!QueryConditionSupport.supportsOperator(operator)) {
                throw new IllegalStateException(where + " 声明了不支持的查询方式：" + operator);
            }
        }
        if (operators.contains("contains") && valueType != ValueType.STRING) {
            throw new IllegalStateException(where + " 的 contains 只适用于字符串列");
        }
        if (valueType == ValueType.BOOLEAN
            && (operators.contains("gt") || operators.contains("gte")
                || operators.contains("lt") || operators.contains("lte"))) {
            throw new IllegalStateException(where + " 是布尔列，不能声明大小比较查询");
        }
    }

    private static ValueType resolveValueType(QueryField annotation, Field field) {
        if (annotation.type() != ValueType.AUTO) {
            return annotation.type();
        }
        Class<?> type = field.getType();
        if (type == String.class) {
            return ValueType.STRING;
        }
        if (type == Long.class || type == long.class || type == Integer.class || type == int.class
            || type == Short.class || type == short.class) {
            return ValueType.LONG;
        }
        if (type == Boolean.class || type == boolean.class) {
            return ValueType.BOOLEAN;
        }
        if (type == LocalDate.class) {
            return ValueType.LOCAL_DATE;
        }
        if (type == LocalDateTime.class) {
            return ValueType.LOCAL_DATE_TIME;
        }
        if (type == BigDecimal.class) {
            return ValueType.BIG_DECIMAL;
        }
        throw new IllegalStateException("实体字段 " + field.getName()
            + " 无法推断查询值类型，请显式声明 @QueryField(type=...)");
    }

    private static String resolveColumn(Field field) {
        TableId tableId = field.getAnnotation(TableId.class);
        if (tableId != null && !tableId.value().isBlank()) {
            return tableId.value();
        }
        TableField tableField = field.getAnnotation(TableField.class);
        if (tableField != null && !tableField.value().isBlank()) {
            return tableField.value();
        }
        return camelToUnderline(field.getName());
    }

    /** 驼峰转下划线，与 MyBatis-Plus 的 map-underscore-to-camel-case 互为逆运算 */
    private static String camelToUnderline(String name) {
        StringBuilder builder = new StringBuilder(name.length() + 4);
        for (int index = 0; index < name.length(); index++) {
            char current = name.charAt(index);
            if (Character.isUpperCase(current)) {
                builder.append('_').append(Character.toLowerCase(current));
            } else {
                builder.append(current);
            }
        }
        return builder.toString();
    }

    private record FieldMeta(String property, String column, ValueType valueType,
                             Set<String> operators, boolean sortable) {
    }
}
