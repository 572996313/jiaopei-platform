package com.cornerstone.core.common.model;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.cornerstone.core.common.model.QueryConditionSupport.FieldSpec;
import com.cornerstone.core.common.model.QueryConditionSupport.ValueType;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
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

    private final Class<T> entityType;
    /** 全部持久化属性 → 列名（含未注解字段，供守卫/默认排序取列名） */
    private final Map<String, String> allColumns;
    /** 前端字段名 → 元数据（conditions 协议用） */
    private final Map<String, FieldMeta> byRequestName;
    private final Map<String, FieldSpec<T>> conditionSpecs;
    private final Map<String, String> sortableColumns;
    /** 主键列（表无 @TableId 时为 null），作为动态排序的稳定兜底列 */
    private final String idColumn;
    /** 默认序与稳定列只在派生副本上赋值，缓存的基实例保持 null/idColumn */
    private String defaultSortColumn;
    private boolean defaultSortAscending;
    private String stableColumn;

    private QueryDefinition(Class<T> entityType,
                            Map<String, String> allColumns,
                            Map<String, FieldMeta> byRequestName,
                            Map<String, FieldSpec<T>> conditionSpecs,
                            Map<String, String> sortableColumns,
                            String idColumn,
                            String defaultSortColumn,
                            boolean defaultSortAscending) {
        this.entityType = entityType;
        this.allColumns = Collections.unmodifiableMap(allColumns);
        this.byRequestName = Collections.unmodifiableMap(byRequestName);
        this.conditionSpecs = Collections.unmodifiableMap(conditionSpecs);
        this.sortableColumns = Collections.unmodifiableMap(sortableColumns);
        this.idColumn = idColumn;
        this.defaultSortColumn = defaultSortColumn;
        this.defaultSortAscending = defaultSortAscending;
        this.stableColumn = idColumn;
    }

    private QueryDefinition(QueryDefinition<T> source) {
        this.entityType = source.entityType;
        this.allColumns = source.allColumns;
        this.byRequestName = source.byRequestName;
        this.conditionSpecs = source.conditionSpecs;
        this.sortableColumns = source.sortableColumns;
        this.idColumn = source.idColumn;
        this.defaultSortColumn = source.defaultSortColumn;
        this.defaultSortAscending = source.defaultSortAscending;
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
     */
    public QueryDefinition<T> defaultSort(String property, boolean ascending) {
        QueryDefinition<T> copy = new QueryDefinition<>(this);
        copy.defaultSortColumn = requireColumn(property);
        copy.defaultSortAscending = ascending;
        return copy;
    }

    /** 声明排序的稳定兜底列（通常是主键）；不声明时用 {@code @TableId} 列 */
    public QueryDefinition<T> stableSort(String property) {
        QueryDefinition<T> copy = new QueryDefinition<>(this);
        copy.stableColumn = requireColumn(property);
        return copy;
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
        if (defaultSortColumn != null) {
            wrapper.orderBy(true, defaultSortAscending, defaultSortColumn);
            if (stableColumn != null && !stableColumn.equals(defaultSortColumn)) {
                wrapper.orderBy(true, true, stableColumn);
            }
        }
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
        String idColumn = null;
        String defaultSortColumn = null;
        boolean defaultSortAscending = true;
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
                    defaultSortColumn = column;
                    defaultSortAscending = annotation.defaultSort() == QueryField.SortOrder.ASC;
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
            }
        }
        // 没有显式声明时统一按创建时间倒序：绝大多数列表"新在前"，
        // 没有 createdAt 的表（关系表、视图）退回主键倒序，至少保证翻页顺序稳定。
        if (defaultSortColumn == null) {
            if (allColumns.containsKey("createdAt")) {
                defaultSortColumn = allColumns.get("createdAt");
                defaultSortAscending = false;
            } else if (idColumn != null) {
                defaultSortColumn = idColumn;
                defaultSortAscending = false;
            }
        }
        return new QueryDefinition<>(entityType, allColumns, byRequestName, conditionSpecs,
            sortableColumns, idColumn, defaultSortColumn, defaultSortAscending);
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
