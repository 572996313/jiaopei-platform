package com.cornerstone.core.common.model;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.model.QueryConditionSupport.FieldSpec;
import com.cornerstone.core.common.model.QueryConditionSupport.ValueType;
import com.cornerstone.core.common.security.SensitiveField;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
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
import java.util.regex.Pattern;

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
 * 客户端传入的字段名只作为白名单的键，绝不拼进 SQL。机构等强制范围由 Service
 * 先应用，再用 {@link #column(String)} 取列名——未注解的字段也能取到列名，
 * 因此守卫不需要为了拿列名而把机构暴露成可查询字段。业务模块自己的范围列
 * （如行业项目里的二级组织列）由对应实体标 {@link QueryField#ignore()} 排除。</p>
 *
 * <p>两种开放方式，按实体显式二选一（同一实体两类定义分别缓存，互不影响）：</p>
 * <ul>
 *   <li>{@link #of(Class)}：白名单显式声明，只有标了 {@link QueryField} 的字段可查可排；</li>
 *   <li>{@link #open(Class)}：整表默认开放，持久化列按 Java 类型自动推断值类型与操作符，
 *       {@link QueryField} 降级为细化（改名、收窄操作符、关键字、默认序）与排除
 *       （{@code ignore=true}）。固定排除主键/逻辑删除/审计列/机构范围列，以及
 *       密码、密钥、令牌类敏感命名；业务模块自己的范围列由对应实体标 {@code ignore=true}
 *       排除；列表配置 {@code query_json} 加一个普通列筛选时后端无需再改代码。</li>
 * </ul>
 *
 * <p>定义按实体类缓存（字段元数据运行期不变），{@link #defaultSort}/{@link #stableSort}
 * 返回派生副本，不会污染共享缓存。</p>
 */
public final class QueryDefinition<T> {

    private static final ConcurrentMap<Class<?>, QueryDefinition<?>> CACHE = new ConcurrentHashMap<>();

    /** {@link #open(Class)} 的独立缓存：同一实体可以同时有白名单式与整表开放式两种定义 */
    private static final ConcurrentMap<Class<?>, QueryDefinition<?>> OPEN_CACHE = new ConcurrentHashMap<>();

    /**
     * 整表开放模式固定不开放的字段名：主键、逻辑删除、审计列，以及机构范围列。
     * 机构范围列属于安全边界（AGENTS：机构不进查询白名单），只能由服务层守卫先应用，
     * 客户端不能按它筛选。业务模块自己的范围列（如二级组织）不在底座硬编码，由实体标
     * {@link QueryField#ignore()} 排除。列名仍可通过 {@link #column(String)} 取到，守卫不受影响。
     */
    private static final Set<String> OPEN_EXCLUDED_PROPERTIES = Set.of(
        "id", "deleted", "institutionId",
        "createdBy", "updatedBy", "updatedAt", "version");

    /**
     * 整表开放模式的敏感命名兜底：字段名（转小写）包含任一关键字即不开放，
     * 避免漏标 {@code @QueryField(ignore=true)} 时密码哈希、令牌类列被拿来逐字符探测。
     */
    private static final List<String> OPEN_SENSITIVE_KEYWORDS = List.of(
        "password", "passwd", "secret", "token", "hash", "salt", "credential", "privatekey");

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
    /** schema 驱动模式（{@link #fromSchema}）下的查询表名；实体模式下不参与，错误文案用它兜底 */
    private final String tableName;
    /** 全部持久化属性 → 列名（含未注解字段，供守卫/默认排序取列名） */
    private final Map<String, String> allColumns;
    /** 前端字段名 → 元数据（conditions 协议用） */
    private final Map<String, FieldMeta> byRequestName;
    private final Map<String, FieldSpec<T>> conditionSpecs;
    private final Map<String, String> sortableColumns;
    /** 参与缺省关键字模糊搜索的字段（前端字段名 → 普通列或加密令牌列） */
    private final Map<String, KeywordTarget> keywordTargets;
    /** 主键列（表无 @TableId 时为 null），作为动态排序的稳定兜底列 */
    private final String idColumn;
    /** 默认序（有序多列）与稳定列只在派生副本上赋值，缓存的基实例保持构建期推导值 */
    private List<SortKey> defaultSorts;
    private String stableColumn;

    private QueryDefinition(Class<T> entityType,
                            String tableName,
                            Map<String, String> allColumns,
                            Map<String, FieldMeta> byRequestName,
                            Map<String, FieldSpec<T>> conditionSpecs,
                            Map<String, String> sortableColumns,
                            Map<String, KeywordTarget> keywordTargets,
                            String idColumn,
                            List<SortKey> defaultSorts) {
        this.entityType = entityType;
        this.tableName = tableName;
        this.allColumns = Collections.unmodifiableMap(allColumns);
        this.byRequestName = Collections.unmodifiableMap(byRequestName);
        this.conditionSpecs = Collections.unmodifiableMap(conditionSpecs);
        this.sortableColumns = Collections.unmodifiableMap(sortableColumns);
        this.keywordTargets = Collections.unmodifiableMap(keywordTargets);
        this.idColumn = idColumn;
        this.defaultSorts = defaultSorts;
        this.stableColumn = idColumn;
    }

    private QueryDefinition(QueryDefinition<T> source) {
        this.entityType = source.entityType;
        this.tableName = source.tableName;
        this.allColumns = source.allColumns;
        this.byRequestName = source.byRequestName;
        this.conditionSpecs = source.conditionSpecs;
        this.sortableColumns = source.sortableColumns;
        this.keywordTargets = source.keywordTargets;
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
        return (QueryDefinition<T>) CACHE.computeIfAbsent(entityType, key -> build(entityType, false));
    }

    /**
     * 整表开放定义：所有持久化列默认可查可排，值类型与默认操作符按 Java 类型推断，
     * 不再需要逐字段写 {@link QueryField}。
     *
     * <p>推断规则：String→STRING（eq/ne/contains/in）、整数与 BigDecimal→LONG/BIG_DECIMAL、
     * Boolean→BOOLEAN、LocalDate/LocalDateTime/LocalTime→对应时间类型（区间比较），
     * 全部另加 isnull/isnotnull 空值判断；无法识别的类型（如枚举、集合）静默跳过。</p>
     *
     * <p>自动不开放：{@link TableLogic} 列、主键、审计列、机构范围列、敏感命名，
     * 以及显式标了 {@code @QueryField(ignore=true)} 的字段。标了 {@link QueryField} 的字段
     * 仍按注解细化（字段名、操作符组合、默认序、关键字、sortable）。</p>
     */
    @SuppressWarnings("unchecked")
    public static <T> QueryDefinition<T> open(Class<T> entityType) {
        return (QueryDefinition<T>) OPEN_CACHE.computeIfAbsent(entityType,
            key -> build(entityType, true));
    }

    /**
     * schema 驱动定义：没有实体类时，从数据库元数据事实（INFORMATION_SCHEMA 列清单）
     * 推导出与 {@link #open} 同构的整表开放定义，供零代码通用列表使用。
     *
     * <p>推导规则与 {@code open} 对齐：列名转驼峰做前端字段名；类型按 MySQL 列类型映射
     * 值类型与默认操作符；固定排除机构/审计/逻辑删除列与敏感命名；无法识别的列类型
     * 静默跳过。唯一强校验是稳定键：没有 id 列直接 400——视图没有主键，COUNT + LIMIT
     * 翻页没有稳定键就会重复/丢行（连表视图编写铁律 3）。</p>
     *
     * <p>列名只来自登记事实（调用方从 INFORMATION_SCHEMA 读出），校验过普通标识符后
     * 才进白名单；客户端传入的字段名仍只作为白名单的键，绝不拼进 SQL。</p>
     *
     * @param tableName 查询表名（视图名），用于错误文案与登记校验
     * @param columns   数据库元数据列清单，列顺序即白名单顺序
     */
    public static QueryDefinition<Object> fromSchema(String tableName, List<SchemaColumn> columns) {
        String table = tableName == null ? "" : tableName.trim();
        if (table.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "查询表名不能为空");
        }
        if (columns == null || columns.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "查询表 " + table + " 没有任何字段：请确认视图已创建且当前账号可读");
        }
        Map<String, String> allColumns = new LinkedHashMap<>();
        String idColumn = null;
        String idProperty = null;
        for (SchemaColumn schemaColumn : columns) {
            String column = schemaColumn == null || schemaColumn.column() == null
                ? "" : schemaColumn.column().trim();
            if (column.isEmpty()) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "查询表 " + table + " 存在空列名，元数据异常");
            }
            if (!SCHEMA_IDENTIFIER.matcher(column).matches()) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "查询表 " + table + " 列名只能包含字母、数字和下划线：" + column);
            }
            String property = underlineToCamel(column);
            if (allColumns.putIfAbsent(property, column) != null) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "查询表 " + table + " 列名转驼峰后重复：" + column);
            }
            if (idColumn == null && "id".equalsIgnoreCase(column)) {
                idColumn = column;
                idProperty = property;
            }
        }
        if (idColumn == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "查询表 " + table + " 缺少稳定键列 id：视图必须带出 id 列，"
                    + "COUNT + LIMIT 翻页没有稳定键会重复/丢行");
        }

        Map<String, FieldMeta> byRequestName = new LinkedHashMap<>();
        Map<String, FieldSpec<Object>> conditionSpecs = new LinkedHashMap<>();
        Map<String, String> sortableColumns = new LinkedHashMap<>();
        for (SchemaColumn schemaColumn : columns) {
            String column = schemaColumn.column().trim();
            String property = underlineToCamel(column);
            // 主键与机构/审计/删除列固定不开放（同 open()），但保留在 allColumns 里
            // 供 ORG_SCOPE、守卫等取列名；敏感命名兜底排除
            if (property.equals(idProperty) || OPEN_EXCLUDED_PROPERTIES.contains(property)) {
                continue;
            }
            String lower = property.toLowerCase(Locale.ROOT);
            boolean sensitive = false;
            for (String keyword : OPEN_SENSITIVE_KEYWORDS) {
                if (lower.contains(keyword) || column.toLowerCase(Locale.ROOT).contains(keyword)) {
                    sensitive = true;
                    break;
                }
            }
            if (sensitive) {
                continue;
            }
            ValueType valueType = schemaValueType(schemaColumn.dataType(), schemaColumn.columnType());
            if (valueType == null) {
                continue;
            }
            Set<String> operators = defaultOperators(valueType);
            conditionSpecs.put(property,
                FieldSpec.column(column, valueType, operators.toArray(String[]::new)));
            sortableColumns.put(property, column);
        }
        // 与 open() 同一兜底：默认按创建时间倒序，没有 createdAt 的视图退回主键倒序
        List<SortKey> defaultSorts = new ArrayList<>();
        if (conditionSpecs.containsKey("createdAt")) {
            defaultSorts.add(new SortKey("createdAt", false));
        } else {
            defaultSorts.add(new SortKey(idProperty, false));
        }
        return new QueryDefinition<>(null, table, allColumns, byRequestName, conditionSpecs,
            sortableColumns, Map.of(), idColumn, List.copyOf(defaultSorts));
    }

    /**
     * schema 驱动定义的一列元数据事实，来自 INFORMATION_SCHEMA（列名/数据类型/完整列类型）。
     * 与 {@link com.cornerstone.core.system.dto.DynamicColumnView} 解耦：
     * common 层不反向依赖 system 层 DTO。
     */
    public record SchemaColumn(String column, String dataType, String columnType) {
    }

    /** schema 列名/查询表名的安全边界：普通标识符，杜绝反引号、空白、注释符混进 SQL */
    private static final Pattern SCHEMA_IDENTIFIER = Pattern.compile("^[A-Za-z0-9_]+$");

    /** schema 驱动的表名登记校验：只接受普通标识符（与 registry/网关的兜底一致） */
    public static boolean isSchemaIdentifier(String name) {
        return name != null && SCHEMA_IDENTIFIER.matcher(name).matches();
    }

    /**
     * 列类型 → 查询值类型；无法识别返回 null（该列不开放，同 open() 静默跳过）。
     *
     * <p>同时接受两套词表：INFORMATION_SCHEMA 原始类型（varchar/bigint/tinyint…）
     * 与动态引擎的归一化类型（text/number/date/datetime/boolean，见
     * {@code DynamicSchemaServiceImpl.dataTypeOf}）——registry 从 viewColumns 的
     * DTO 拿到的就是归一化口径。归一化的 number 是 int/decimal 合并，取
     * BIG_DECIMAL 作为值类型的超集（整数用 BigDecimal 比较语义无损）。</p>
     */
    private static ValueType schemaValueType(String dataType, String columnType) {
        String type = dataType == null ? "" : dataType.toLowerCase(Locale.ROOT);
        String raw = columnType == null ? "" : columnType.toLowerCase(Locale.ROOT);
        return switch (type) {
            case "tinyint" -> raw.startsWith("tinyint(1)") ? ValueType.BOOLEAN : ValueType.LONG;
            case "smallint", "mediumint", "int", "integer", "bigint", "bit" -> ValueType.LONG;
            case "decimal", "numeric", "float", "double", "real", "number" -> ValueType.BIG_DECIMAL;
            case "date" -> ValueType.LOCAL_DATE;
            case "datetime", "timestamp" -> ValueType.LOCAL_DATE_TIME;
            case "time" -> ValueType.LOCAL_TIME;
            case "varchar", "char", "tinytext", "mediumtext", "longtext",
                 "enum", "set", "json", "text" -> ValueType.STRING;
            case "boolean" -> ValueType.BOOLEAN;
            default -> null;
        };
    }

    /**
     * 下划线转驼峰：institution_id → institutionId。与 {@link #camelToUnderline} 互为逆运算；
     * 非 snake 字符统一小写化（规范要求视图列全小写蛇形，这里只是兜底）。
     * public 供 schema 取数网关生成同口径的列别名，保证行键与白名单字段名一致。
     */
    public static String underlineToCamel(String name) {
        if (name == null || name.isEmpty()) {
            return "";
        }
        StringBuilder builder = new StringBuilder(name.length());
        boolean upperNext = false;
        for (int index = 0; index < name.length(); index++) {
            char current = name.charAt(index);
            if (current == '_') {
                upperNext = true;
                continue;
            }
            if (upperNext) {
                builder.append(Character.toUpperCase(current));
                upperNext = false;
            } else {
                builder.append(Character.toLowerCase(current));
            }
        }
        return builder.toString();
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
            throw new IllegalStateException(displayName()
                + " 的默认排序不能为空，至少声明一列");
        }
        List<SortKey> resolved = new ArrayList<>(keys.length);
        for (SortKey key : keys) {
            if (key == null) {
                throw new IllegalStateException(displayName()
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
     * 分页接口（{@link PageQuery}）与全量数组接口（{@link ConditionQuery}）共用本方法。
     */
    public void apply(QueryWrapper<T> wrapper, ListQuery query) {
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
     * 应用关键字模糊搜索（注解候选集模式）：默认匹配实体上所有 {@code @QueryField(keyword=true)} 的字段，
     * 客户端可用 {@code keywordFields}（JSON 数组字符串）收窄到其中若干字段。
     *
     * <p>这是 {@code of()} 白名单模式的语义：候选集由实体注解声明，配置/请求只能收窄。
     * 通用列表（配置驱动）不走本方法，改用 {@link #applyConfiguredKeyword}——配置里写了什么
     * 就匹配什么，代码只做明确禁止。未知字段、空数组、重复字段一律中文 400。</p>
     *
     * @return true 表示已追加 OR LIKE 条件；false 表示没有关键字或本实体未声明候选字段
     */
    public boolean applyKeyword(QueryWrapper<T> wrapper, String keyword, String keywordFieldsJson) {
        if (keyword == null || keyword.isBlank() || keywordTargets.isEmpty()) {
            return false;
        }
        Map<String, KeywordTarget> selected = selectKeywordColumns(keywordFieldsJson);
        return applyKeywordTargets(wrapper, keyword, selected);
    }

    /**
     * 应用关键字模糊搜索（配置驱动模式）：匹配字段由列表配置显式声明（{@code query_json}
     * 里 {@code field=keyword} 控件的 {@code keywordFields}），配置了什么就匹配什么，
     * 代码只做明确禁止校验，不再由 {@code @QueryField(keyword=true)} 声明候选集。
     *
     * <p>禁止清单（全部中文 400 并列出可配字段全集）：字段不存在；机构/审计/逻辑删除/
     * {@code ignore=true}/敏感命名等不开放列；非字符串列（关键字是 LIKE 语义）；
     * 加密字段未开启模糊搜索（缺令牌伴生列）。护栏保留：最多 {@value #MAX_KEYWORD_FIELDS}
     * 个字段、重复字段拒绝——这是防配置错误，不是缩小范围。</p>
     *
     * @param fields 配置声明的关键字匹配字段（实体属性名/前端字段名）；空列表表示该页未配置关键字
     * @return true 表示已追加 OR LIKE 条件；false 表示没有关键字或配置未声明字段
     */
    public boolean applyConfiguredKeyword(QueryWrapper<T> wrapper, String keyword, List<String> fields) {
        if (keyword == null || keyword.isBlank() || fields == null || fields.isEmpty()) {
            return false;
        }
        return applyKeywordTargets(wrapper, keyword, resolveKeywordTargets(fields));
    }

    /** 按禁止清单校验配置声明的字段，并解析成关键字匹配目标。 */
    private Map<String, KeywordTarget> resolveKeywordTargets(List<String> fields) {
        if (fields.size() > MAX_KEYWORD_FIELDS) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "关键字匹配字段最多 " + MAX_KEYWORD_FIELDS + " 个，当前 " + fields.size() + " 个");
        }
        Map<String, KeywordTarget> selected = new LinkedHashMap<>();
        for (String field : fields) {
            String name = field == null ? "" : field.trim();
            if (name.isEmpty()) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "关键字匹配字段不能为空字符串");
            }
            if (selected.containsKey(name)) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "关键字匹配字段重复：" + name);
            }
            FieldSpec<T> spec = conditionSpecs.get(name);
            if (spec == null) {
                boolean knownColumn = allColumns.containsKey(name) || byRequestName.containsKey(name);
                if (knownColumn) {
                    throw new BusinessException(ResultCode.BAD_REQUEST,
                        "关键字匹配字段不开放：" + name
                            + "（机构范围/审计/敏感等列不参与关键字匹配），可选值："
                            + String.join("、", new TreeSet<>(conditionSpecs.keySet())));
                }
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "不支持的关键字匹配字段：" + name + "，可选值："
                        + String.join("、", new TreeSet<>(conditionSpecs.keySet())));
            }
            if (spec.valueType() != ValueType.STRING) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "关键字匹配字段必须是字符串列：" + name);
            }
            if (spec.encrypted()) {
                if (spec.searchTokenColumn() == null) {
                    throw new BusinessException(ResultCode.BAD_REQUEST,
                        "加密字段未开启模糊搜索，不能参与关键字匹配：" + name);
                }
                selected.put(name, new KeywordTarget(spec.columnName(), spec.searchTokenColumn(), true));
            } else {
                selected.put(name, new KeywordTarget(spec.columnName(), null, false));
            }
        }
        return selected;
    }

    /** 关键字 OR 组的统一拼装：普通列 LIKE、加密列令牌 JSON_CONTAINS，两模式共用 */
    private boolean applyKeywordTargets(QueryWrapper<T> wrapper, String keyword,
                                        Map<String, KeywordTarget> selected) {
        if (selected.isEmpty()) {
            return false;
        }
        String trimmed = keyword.trim();
        // 与 conditions 的 contains 同一口径：普通列先转义通配符再 LIKE；加密列走令牌 JSON_CONTAINS
        String escaped = QueryConditionSupport.escapeLike(trimmed);
        String token = null;
        if (selected.values().stream().anyMatch(KeywordTarget::encrypted)) {
            token = com.cornerstone.core.common.security.SensitiveCipher.current().searchToken(trimmed);
        }
        final String searchToken = token;
        wrapper.and(w -> {
            boolean first = true;
            for (KeywordTarget target : selected.values()) {
                if (target.encrypted()) {
                    String sql = "JSON_CONTAINS(" + target.tokenColumn() + ", JSON_QUOTE({0}))";
                    if (first) {
                        w.apply(sql, searchToken);
                    } else {
                        w.or().apply(sql, searchToken);
                    }
                } else if (first) {
                    w.like(target.column(), escaped);
                } else {
                    w.or().like(target.column(), escaped);
                }
                first = false;
            }
        });
        return true;
    }

    /** 解析并校验客户端传入的关键字字段子集；null 表示未传，使用全部候选字段 */
    private Map<String, KeywordTarget> selectKeywordColumns(String keywordFieldsJson) {
        if (keywordFieldsJson == null || keywordFieldsJson.isBlank()) {
            return keywordTargets;
        }
        List<String> requested = parseKeywordFields(keywordFieldsJson);
        Map<String, KeywordTarget> selected = new LinkedHashMap<>();
        for (String field : requested) {
            KeywordTarget target = keywordTargets.get(field);
            if (target == null) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "不支持的关键字匹配字段：" + field + "，可选值："
                        + String.join("、", new TreeSet<>(keywordTargets.keySet())));
            }
            selected.put(field, target);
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
     * <p>调用方须先在同一个 wrapper 上应用与分页查询一致的 WHERE（机构范围守卫与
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
     * 取属性对应的列名，供机构等强制范围条件使用。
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
                displayName() + " 未声明字段：" + propertyOrName);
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
        Map<String, String> columns = new LinkedHashMap<>();
        keywordTargets.forEach((key, target) -> columns.put(key, target.column()));
        return Collections.unmodifiableMap(columns);
    }

    public Class<T> entityType() {
        return entityType;
    }

    private String requireColumn(String property) {
        String column = allColumns.get(property);
        if (column == null) {
            throw new IllegalStateException(
                displayName() + " 未声明字段：" + property);
        }
        return column;
    }

    /** 错误文案里的主体名：实体模式带实体类名，schema 模式带查询表名 */
    private String displayName() {
        return entityType != null ? "实体 " + entityType.getSimpleName() : "查询表 " + tableName;
    }

    private static <T> QueryDefinition<T> build(Class<T> entityType, boolean open) {
        Map<String, String> allColumns = new LinkedHashMap<>();
        Map<String, FieldMeta> byRequestName = new LinkedHashMap<>();
        Map<String, FieldSpec<T>> conditionSpecs = new LinkedHashMap<>();
        Map<String, String> sortableColumns = new LinkedHashMap<>();
        Map<String, KeywordTarget> keywordTargets = new LinkedHashMap<>();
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
                if (annotation != null && annotation.ignore()) {
                    // ignore 是「显式排除」，与开放模式无关：白名单模式标了也不开放
                    continue;
                }
                if (!open) {
                    if (annotation == null) {
                        continue;
                    }
                } else if (!openFieldAllowed(field, annotation)) {
                    continue;
                }
                // 整表开放 + 无注解列：类型推断不出来（枚举、集合等）就静默跳过，不拖垮整张表
                ValueType valueType = annotation != null
                    ? resolveValueType(annotation, field) : inferValueType(field);
                if (valueType == null) {
                    continue;
                }
                Set<String> operators = resolveOperators(entityType, field, annotation, valueType, open);
                validateOperators(entityType, field, operators, valueType);
                SensitiveField sensitive = field.getAnnotation(SensitiveField.class);
                boolean encrypted = sensitive != null
                    && sensitive.storage() == SensitiveField.Storage.ENCRYPT;
                String searchTokenColumn = null;
                if (encrypted) {
                    boolean explicitOperators = annotation != null
                        && (annotation.keyword() || annotation.preset() != QueryField.OpsPreset.NONE
                            || annotation.ops().length > 0);
                    if (!sensitive.fuzzySearch() && operators.contains("contains")) {
                        if (explicitOperators) {
                            throw new IllegalStateException("实体 " + entityType.getSimpleName()
                                + " 加密字段 " + field.getName()
                                + " 声明了 contains，必须同时 fuzzySearch=true");
                        }
                        // 整表开放按字符串推断出的默认 contains：未声明令牌列时静默收窄
                        operators = new LinkedHashSet<>(operators);
                        operators.remove("contains");
                    }
                    validateEncryptedField(entityType, field, sensitive, operators, valueType);
                    if (sensitive.fuzzySearch()) {
                        Field searchField = findField(entityType, field.getName() + "Search");
                        if (searchField == null) {
                            throw new IllegalStateException("实体 " + entityType.getSimpleName() + " 加密字段 "
                                + field.getName() + " 标记了 fuzzySearch=true，但缺少伴生属性 "
                                + field.getName() + "Search");
                        }
                        searchTokenColumn = resolveColumn(searchField);
                    }
                }
                boolean sortable = annotation == null || annotation.sortable();
                String requestName = annotation == null || annotation.value().isBlank()
                    ? field.getName() : annotation.value();
                if (annotation != null && annotation.defaultSort() != QueryField.SortOrder.NONE) {
                    if (defaultSortField != null) {
                        throw new IllegalStateException("实体 " + entityType.getSimpleName()
                            + " 只能声明一个默认排序字段：" + defaultSortField + " 与 " + field.getName());
                    }
                    if (!sortable) {
                        throw new IllegalStateException("实体 " + entityType.getSimpleName() + " 字段 "
                            + field.getName() + " 声明了默认排序，但 sortable=false");
                    }
                    defaultSortField = field.getName();
                    defaultSorts.add(new SortKey(field.getName(),
                        annotation.defaultSort() == QueryField.SortOrder.ASC));
                }
                FieldMeta meta = new FieldMeta(field.getName(), column, valueType, operators, sortable);
                if (byRequestName.putIfAbsent(requestName, meta) != null) {
                    throw new IllegalStateException("实体 " + entityType.getSimpleName()
                        + " 的查询字段名重复：" + requestName);
                }
                conditionSpecs.put(requestName, encrypted
                    ? FieldSpec.encryptedColumn(column, searchTokenColumn, valueType,
                        operators.toArray(String[]::new))
                    : FieldSpec.column(column, valueType, operators.toArray(String[]::new)));
                if (sortable) {
                    sortableColumns.put(requestName, column);
                }
                if (annotation != null && annotation.keyword()) {
                    // 关键字靠 LIKE/令牌包含实现，没有 contains 的字段标 keyword=true 属于配置错误
                    if (!operators.contains("contains")) {
                        throw new IllegalStateException("实体 " + entityType.getSimpleName() + " 字段 "
                            + field.getName() + " 标记了 keyword=true，但操作符不含 contains");
                    }
                    keywordTargets.put(requestName,
                        new KeywordTarget(column, searchTokenColumn, encrypted));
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
        return new QueryDefinition<>(entityType, null, allColumns, byRequestName, conditionSpecs,
            sortableColumns, keywordTargets, idColumn, List.copyOf(defaultSorts));
    }

    /** 整表开放模式的字段排除：逻辑删除列、固定排除列、敏感命名（ignore 在调用方先处理） */
    private static boolean openFieldAllowed(Field field, QueryField annotation) {
        if (annotation != null && annotation.ignore()) {
            return false;
        }
        if (field.isAnnotationPresent(TableLogic.class)) {
            return false;
        }
        String name = field.getName();
        if (OPEN_EXCLUDED_PROPERTIES.contains(name)) {
            return false;
        }
        String lower = name.toLowerCase(Locale.ROOT);
        for (String keyword : OPEN_SENSITIVE_KEYWORDS) {
            if (lower.contains(keyword)) {
                return false;
            }
        }
        return true;
    }

    /**
     * 解析字段允许的操作符：{@code preset} 与 {@code ops} 只能二选一，都声明属于服务端配置错误。
     * 整表开放模式下注解两者都没配时用按类型推断的默认组合；白名单模式仍按 {@code eq}。
     */
    private static Set<String> resolveOperators(Class<?> entityType, Field field, QueryField annotation,
                                                ValueType valueType, boolean open) {
        if (annotation != null) {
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
        }
        // 注解只用来改名/排序/关键字（或整表开放下根本没注解）时，操作符按类型推断
        return open ? defaultOperators(valueType) : Set.of("eq");
    }

    private static Set<String> normalizeOperators(String[] declared) {
        Set<String> normalized = new LinkedHashSet<>();
        for (String operator : declared) {
            normalized.add(operator.trim().toLowerCase(Locale.ROOT));
        }
        return normalized;
    }

    /**
     * 整表开放模式的默认操作符组合：字符串可模糊/多选，数值与时间可比较区间，
     * 布尔只做相等/不等；所有类型都带空值判断。
     */
    private static Set<String> defaultOperators(ValueType valueType) {
        Set<String> operators = new LinkedHashSet<>();
        switch (valueType) {
            case STRING -> operators.addAll(List.of("eq", "ne", "contains", "in"));
            case BOOLEAN -> operators.addAll(List.of("eq", "ne"));
            case LONG, BIG_DECIMAL, LOCAL_DATE, LOCAL_DATE_TIME, LOCAL_TIME ->
                operators.addAll(List.of("eq", "ne", "gt", "gte", "lt", "lte", "in"));
            case AUTO -> throw new IllegalStateException("查询字段的值类型未推断");
        }
        operators.add("isnull");
        operators.add("isnotnull");
        return operators;
    }

    /**
     * 加密字段的查询约束：只支持等值/多选/空值/包含（包含需 fuzzySearch=true 的令牌列），
     * 不支持大小比较（确定性密文无保序语义）。
     */
    private static void validateEncryptedField(Class<?> entityType, Field field,
                                               SensitiveField sensitive, Set<String> operators,
                                               ValueType valueType) {
        String where = "实体 " + entityType.getSimpleName() + " 加密字段 " + field.getName();
        if (valueType != ValueType.STRING) {
            throw new IllegalStateException(where + " 只支持字符串类型");
        }
        for (String op : operators) {
            if (Set.of("gt", "gte", "lt", "lte").contains(op)) {
                throw new IllegalStateException(where + " 不支持大小比较查询：" + op);
            }
        }
    }

    private static Field findField(Class<?> type, String name) {
        for (Class<?> current = type; current != null && current != Object.class;
             current = current.getSuperclass()) {
            try {
                return current.getDeclaredField(name);
            } catch (NoSuchFieldException ignored) {
                // 继续向父类查找
            }
        }
        return null;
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
        ValueType inferred = inferValueType(field);
        if (inferred != null) {
            return inferred;
        }
        throw new IllegalStateException("实体字段 " + field.getName()
            + " 无法推断查询值类型，请显式声明 @QueryField(type=...)");
    }

    /** 按 Java 类型推断查询值类型；无法推断返回 null（整表开放模式静默跳过该列） */
    private static ValueType inferValueType(Field field) {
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
        if (type == LocalTime.class) {
            return ValueType.LOCAL_TIME;
        }
        if (type == BigDecimal.class) {
            return ValueType.BIG_DECIMAL;
        }
        return null;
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

    /** 关键字搜索目标：普通列走 LIKE；加密列走令牌列 JSON_CONTAINS(token_column, JSON_QUOTE(?)) */
    private record KeywordTarget(String column, String tokenColumn, boolean encrypted) {
    }
}
