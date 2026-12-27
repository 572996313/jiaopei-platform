package com.cornerstone.core.common.model;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.security.SensitiveCipher;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * 分页列表的可配置查询条件执行器。
 *
 * <p>入参是 GET 单参数 {@code conditions}，值为 JSON 数组，每项形如
 * {@code {"field":"channel","op":"in","values":["referral","walk_in"]}}。
 * 字段名、列、允许的操作符全部来自各接口显式声明的白名单，客户端无法指定列名或 SQL，
 * 因此不存在拼接注入面；值一律走 MyBatis-Plus 的参数绑定。</p>
 *
 * <p>约束（违反一律返回中文 400）：条件条数 ≤ {@value #MAX_CONDITIONS}，{@code in} 值个数
 * ≤ {@value #MAX_IN_VALUES}，单值长度 ≤ {@value #MAX_VALUE_LENGTH}，原文长度
 * ≤ {@value #MAX_JSON_LENGTH}。多条件之间取 AND，调用方须先应用机构/校区等强制范围，
 * 再用本类追加客户端条件，避免条件放宽可见范围。</p>
 */
public final class QueryConditionSupport {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final int MAX_JSON_LENGTH = 4096;

    private static final int MAX_CONDITIONS = 10;

    private static final int MAX_IN_VALUES = 200;

    private static final int MAX_VALUE_LENGTH = 64;

    /**
     * 与消息事件条件同一套词表：用户口语的 like 对应 contains，不另造同义词。
     * isnull/isnotnull 是空值判断，不带查询值；入参操作符统一转小写后再匹配，
     * 所以前端写 isNull/isNotNull 也能识别。
     */
    private static final Set<String> ALL_OPERATORS =
        Set.of("eq", "ne", "gt", "gte", "lt", "lte", "contains", "in", "isnull", "isnotnull");

    /** 空值判断操作符：只判断列是否为 NULL，不接收查询值 */
    private static final String OP_IS_NULL = "isnull";

    private static final String OP_IS_NOT_NULL = "isnotnull";

    /** 前端时间控件传的是 yyyy-MM-dd HH:mm:ss（带空格），ISO 的 T 分隔也接受 */
    private static final DateTimeFormatter DATE_TIME_FORMATTER =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private QueryConditionSupport() {
    }

    /** 字段值的比较类型，决定入参如何解析成列可比较的值 */
    public enum ValueType {
        STRING,
        LONG,
        LOCAL_DATE,
        LOCAL_DATE_TIME,
        LOCAL_TIME,
        BOOLEAN,
        BIG_DECIMAL,
        /**
         * 仅用于 {@code @QueryField} 的缺省值：由实体字段的 Java 类型推断，
         * 执行器本身不接受该值（推断发生在 {@link QueryDefinition} 构建阶段）。
         */
        AUTO
    }

    /**
     * 单个可查字段的规格。
     *
     * @param column     同表列（LambdaQueryWrapper 用）；字符串列查询传 null
     * @param columnName 同表列名（QueryWrapper 用）；Lambda 查询传 null
     * @param operators  该字段允许的操作符
     * @param valueType  值类型
     * @param custom     自定义条件（联表、子查询），仅 Lambda 查询支持；非 null 时忽略 column 与内置操作符实现
     * @param encrypted  是否确定性加密存储（等值/多选查询前把值翻译为密文）
     * @param searchTokenColumn 模糊搜索令牌伴生列名（加密字段的 contains 走 JSON_CONTAINS）；非加密为 null
     * @param valueEncoder 明文 → 存入列的值（加密字段为确定性加密，非加密为 null）
     * @param tokenEncoder 查询文本 → 搜索令牌（非加密为 null）
     */
    public record FieldSpec<T>(SFunction<T, ?> column,
                               String columnName,
                               Set<String> operators,
                               ValueType valueType,
                               BiConsumer<LambdaQueryWrapper<T>, Condition> custom,
                               boolean encrypted,
                               String searchTokenColumn,
                               Function<String, Object> valueEncoder,
                               Function<String, String> tokenEncoder) {

        /** 同表列字段（Lambda 版） */
        public static <T> FieldSpec<T> column(SFunction<T, ?> column, ValueType valueType,
                                              String... operators) {
            return new FieldSpec<>(column, null, Set.of(operators), valueType, null,
                false, null, null, null);
        }

        /** 同表列字段（字符串列名版，供注解驱动的 QueryDefinition 使用） */
        public static <T> FieldSpec<T> column(String columnName, ValueType valueType,
                                              String... operators) {
            return new FieldSpec<>(null, columnName, Set.of(operators), valueType, null,
                false, null, null, null);
        }

        /**
         * 确定性加密列（字符串列名版）：eq/ne/in 用确定性加密值，contains 用 HMAC 子串令牌。
         * 加解密器在运行期经 {@link SensitiveCipher#current()} 取用，构建期不触碰密钥。
         */
        public static <T> FieldSpec<T> encryptedColumn(String columnName, String searchTokenColumn,
                                                       ValueType valueType, String... operators) {
            return new FieldSpec<>(null, columnName, Set.of(operators), valueType, null,
                true, searchTokenColumn,
                value -> SensitiveCipher.current().encryptDeterministic(value),
                value -> SensitiveCipher.current().searchToken(value));
        }

        /** 联表/子查询字段：SQL 片段写死在服务端，值用 {0}/{1} 绑定 */
        public static <T> FieldSpec<T> custom(ValueType valueType,
                                              BiConsumer<LambdaQueryWrapper<T>, Condition> custom,
                                              String... operators) {
            return new FieldSpec<>(null, null, Set.of(operators), valueType, custom,
                false, null, null, null);
        }
    }

    /**
     * 已校验的一条条件。value 是单值（eq/ne/gt/gte/lt/lte/contains），
     * values 是 {@code in} 的取值列表，二者按 op 只有一个有值。
     */
    public record Condition(String field, String op, String value, List<String> values) {
    }

    /**
     * 按白名单把 conditions 追加到查询条件上（Lambda 版，支持联表/子查询 custom 条件）。
     *
     * @param conditionsJson 客户端传入的 JSON 字符串，null/空白表示无条件
     * @param specs          本接口声明的可查字段，键为前端字段名
     */
    public static <T> void apply(LambdaQueryWrapper<T> wrapper, String conditionsJson,
                                 Map<String, FieldSpec<T>> specs) {
        for (Condition condition : parse(conditionsJson, specs)) {
            FieldSpec<T> spec = specs.get(condition.field());
            if (spec.custom() != null) {
                spec.custom().accept(wrapper, condition);
                continue;
            }
            applyBuiltIn(wrapper, spec.column(), condition, spec.valueType());
        }
    }

    /**
     * 按白名单把 conditions 追加到查询条件上（字符串列名版，供注解驱动的
     * {@link QueryDefinition} 使用）。列名来自实体注解，客户端无法指定；
     * 联表/子查询的 custom 条件只支持 Lambda 版，这里遇到即视为服务端编程错误。
     */
    public static <T> void apply(QueryWrapper<T> wrapper, String conditionsJson,
                                 Map<String, FieldSpec<T>> specs) {
        for (Condition condition : parse(conditionsJson, specs)) {
            FieldSpec<T> spec = specs.get(condition.field());
            if (spec.custom() != null || spec.columnName() == null) {
                throw new IllegalStateException("字符串列查询不接受 custom 条件：" + condition.field());
            }
            applyBuiltIn(wrapper, spec, condition);
        }
    }

    /** 操作符是否在全局词表内：供注解在启动期校验拼写，避免到请求时才 400 */
    public static boolean supportsOperator(String operator) {
        return operator != null && ALL_OPERATORS.contains(operator.toLowerCase(Locale.ROOT));
    }

    /** LIKE 转义：反斜杠、百分号、下划线按字面量匹配，避免用户输入被当成通配符 */
    public static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static <T> List<Condition> parse(String conditionsJson, Map<String, FieldSpec<T>> specs) {
        if (conditionsJson == null || conditionsJson.isBlank()) {
            return List.of();
        }
        if (conditionsJson.length() > MAX_JSON_LENGTH) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "查询条件过长，最多 " + MAX_JSON_LENGTH + " 个字符");
        }
        JsonNode array = parseArray(conditionsJson);
        if (array.size() > MAX_CONDITIONS) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "查询条件最多 " + MAX_CONDITIONS + " 条");
        }
        List<Condition> conditions = new ArrayList<>(array.size());
        for (JsonNode node : array) {
            conditions.add(parseOne(node, specs));
        }
        return conditions;
    }

    private static JsonNode parseArray(String json) {
        try {
            JsonNode node = MAPPER.readTree(json);
            if (node == null || !node.isArray()) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "查询条件必须是 JSON 数组");
            }
            return node;
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "查询条件不是合法的 JSON：" + exception.getMessage());
        }
    }

    private static <T> Condition parseOne(JsonNode node, Map<String, FieldSpec<T>> specs) {
        if (node == null || !node.isObject()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "查询条件的每一项必须是对象");
        }
        String field = text(node.get("field"));
        if (field == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "查询条件缺少 field");
        }
        FieldSpec<T> spec = specs.get(field);
        if (spec == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "不支持的查询字段：" + field + "，可选值：" + String.join("、", new TreeSet<>(specs.keySet())));
        }
        String op = text(node.get("op"));
        op = op == null ? "eq" : op.toLowerCase(Locale.ROOT);
        if (!ALL_OPERATORS.contains(op)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "不支持的查询方式：" + op);
        }
        if (!spec.operators().contains(op)) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "字段 " + field + " 不支持查询方式：" + op + "，可用："
                    + String.join("、", new TreeSet<>(spec.operators())));
        }
        return buildCondition(field, op, node, spec.valueType());
    }

    private static Condition buildCondition(String field, String op, JsonNode node, ValueType valueType) {
        if (OP_IS_NULL.equals(op) || OP_IS_NOT_NULL.equals(op)) {
            // 空值判断不带值：前端下拉里「为空」这类选项的 value 只是界面占位，不参与查询
            return new Condition(field, op, null, null);
        }
        if ("in".equals(op)) {
            JsonNode valuesNode = node.get("values");
            if (valuesNode == null || !valuesNode.isArray()) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "字段 " + field + " 使用 in 时必须提供 values 数组");
            }
            if (valuesNode.size() == 0) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "字段 " + field + " 的 in 取值不能为空");
            }
            if (valuesNode.size() > MAX_IN_VALUES) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "字段 " + field + " 的 in 取值最多 " + MAX_IN_VALUES + " 个");
            }
            List<String> values = new ArrayList<>(valuesNode.size());
            for (JsonNode item : valuesNode) {
                String value = requireValue(field, text(item));
                checkLength(field, value);
                validateTyped(field, value, valueType);
                values.add(value);
            }
            return new Condition(field, op, null, List.copyOf(values));
        }

        if (node.has("values")) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "字段 " + field + " 的查询方式 " + op + " 不接受 values 数组，请用 value");
        }
        String value = requireValue(field, text(node.get("value")));
        checkLength(field, value);
        validateTyped(field, value, valueType);
        return new Condition(field, op, value, null);
    }

    /**
     * 单值按字段声明的值类型预校验：不能等到绑定阶段才抛未包装的解析异常（500）。
     */
    private static void validateTyped(String field, String value, ValueType valueType) {
        switch (valueType) {
            case LONG -> parseLong(field, value);
            case LOCAL_DATE -> parseDate(field, value);
            case LOCAL_DATE_TIME -> parseDateTime(field, value);
            case LOCAL_TIME -> parseTime(field, value);
            case BOOLEAN -> parseBoolean(field, value);
            case BIG_DECIMAL -> parseDecimal(field, value);
            case STRING -> {
            }
            case AUTO -> throw new IllegalStateException("查询字段 " + field + " 的值类型未推断");
        }
    }

    private static <T> void applyBuiltIn(LambdaQueryWrapper<T> wrapper, SFunction<T, ?> column,
                                         Condition condition, ValueType valueType) {
        String op = condition.op();
        if ("in".equals(op)) {
            // in 的取值已按值类型校验过，按列类型绑定后交给 MyBatis-Plus
            wrapper.in(column, typedValues(condition.values(), valueType));
            return;
        }
        if (OP_IS_NULL.equals(op)) {
            wrapper.isNull(column);
            return;
        }
        if (OP_IS_NOT_NULL.equals(op)) {
            wrapper.isNotNull(column);
            return;
        }
        Object value = typedValue(condition.value(), valueType);
        switch (op) {
            case "eq" -> wrapper.eq(column, value);
            case "ne" -> wrapper.ne(column, value);
            case "gt" -> wrapper.gt(column, value);
            case "gte" -> wrapper.ge(column, value);
            case "lt" -> wrapper.lt(column, value);
            case "lte" -> wrapper.le(column, value);
            // MyBatis-Plus 的 like 会自己包 %…%，这里只传转义后的值，不要重复包
            case "contains" -> wrapper.like(column, escapeLike(condition.value()));
            default -> throw new BusinessException(ResultCode.BAD_REQUEST, "不支持的查询方式：" + op);
        }
    }

    private static <T> void applyBuiltIn(QueryWrapper<T> wrapper, FieldSpec<T> spec,
                                         Condition condition) {
        String column = spec.columnName();
        ValueType valueType = spec.valueType();
        String op = condition.op();
        if ("in".equals(op)) {
            List<?> values = typedValues(condition.values(), valueType);
            if (spec.encrypted()) {
                values = values.stream()
                    .map(value -> spec.valueEncoder().apply(String.valueOf(value)))
                    .toList();
            }
            wrapper.in(column, values);
            return;
        }
        if (OP_IS_NULL.equals(op)) {
            wrapper.isNull(column);
            return;
        }
        if (OP_IS_NOT_NULL.equals(op)) {
            wrapper.isNotNull(column);
            return;
        }
        if ("contains".equals(op) && spec.encrypted()) {
            if (spec.searchTokenColumn() == null || spec.tokenEncoder() == null) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "字段 " + condition.field() + " 未启用模糊搜索");
            }
            // 加密字段的 contains 走 JSON_CONTAINS(令牌列, HMAC(查询值))，不比对密文也不暴露明文
            wrapper.apply("JSON_CONTAINS(" + spec.searchTokenColumn() + ", JSON_QUOTE({0}))",
                spec.tokenEncoder().apply(condition.value()));
            return;
        }
        Object value = typedValue(condition.value(), valueType);
        if (spec.encrypted() && ("eq".equals(op) || "ne".equals(op))) {
            value = spec.valueEncoder().apply(String.valueOf(value));
        }
        switch (op) {
            case "eq" -> wrapper.eq(column, value);
            case "ne" -> wrapper.ne(column, value);
            case "gt" -> wrapper.gt(column, value);
            case "gte" -> wrapper.ge(column, value);
            case "lt" -> wrapper.lt(column, value);
            case "lte" -> wrapper.le(column, value);
            case "contains" -> wrapper.like(column, escapeLike(condition.value()));
            default -> throw new BusinessException(ResultCode.BAD_REQUEST, "不支持的查询方式：" + op);
        }
    }

    private static List<?> typedValues(List<String> values, ValueType valueType) {
        return switch (valueType) {
            case LONG -> values.stream().map(Long::valueOf).toList();
            case LOCAL_DATE -> values.stream().map(LocalDate::parse).toList();
            case LOCAL_DATE_TIME -> values.stream().map(value -> parseDateTime("", value)).toList();
            case LOCAL_TIME -> values.stream().map(value -> parseTime("", value)).toList();
            case BOOLEAN -> values.stream().map(value -> parseBoolean("", value)).toList();
            case BIG_DECIMAL -> values.stream().map(value -> new BigDecimal(value)).toList();
            case STRING -> values;
            case AUTO -> throw new IllegalStateException("查询条件的值类型未推断");
        };
    }

    /**
     * 单值按字段声明的值类型转换：日期列要传 LocalDate/LocalDateTime，数字列要传 Long/BigDecimal，
     * 否则 JDBC 驱动按字符串比较会得出错误结果（日期尤其明显）。
     * 解析失败在 buildCondition 阶段已拦截，这里不会抛业务异常。
     */
    private static Object typedValue(String value, ValueType valueType) {
        return switch (valueType) {
            case LONG -> Long.valueOf(value);
            case LOCAL_DATE -> LocalDate.parse(value);
            case LOCAL_DATE_TIME -> parseDateTime("", value);
            case LOCAL_TIME -> parseTime("", value);
            case BOOLEAN -> parseBoolean("", value);
            case BIG_DECIMAL -> new BigDecimal(value);
            case STRING -> value;
            case AUTO -> throw new IllegalStateException("查询条件的值类型未推断");
        };
    }

    private static void checkLength(String field, String value) {
        if (value.length() > MAX_VALUE_LENGTH) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "字段 " + field + " 的查询值过长，最多 " + MAX_VALUE_LENGTH + " 个字符");
        }
    }

    private static String requireValue(String field, String value) {
        if (value == null || value.isBlank()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "字段 " + field + " 的查询值不能为空");
        }
        return value.trim();
    }

    private static Long parseLong(String field, String value) {
        try {
            return Long.valueOf(value);
        } catch (NumberFormatException exception) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "字段 " + field + " 的查询值必须是数字：" + value);
        }
    }

    private static LocalDate parseDate(String field, String value) {
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException exception) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "字段 " + field + " 的查询值必须是日期(YYYY-MM-DD)：" + value);
        }
    }

    private static LocalDateTime parseDateTime(String field, String value) {
        try {
            // 前端时间控件用空格分隔（yyyy-MM-dd HH:mm:ss），ISO 用 T 分隔，两种都收
            return LocalDateTime.parse(value.replace(' ', 'T'));
        } catch (DateTimeParseException ignored) {
            try {
                return LocalDateTime.parse(value, DATE_TIME_FORMATTER);
            } catch (DateTimeParseException exception) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "字段 " + field + " 的查询值必须是日期时间(YYYY-MM-DD HH:mm:ss)：" + value);
            }
        }
    }

    /** 时间列接受 HH:mm:ss 与 HH:mm 两种写法 */
    private static LocalTime parseTime(String field, String value) {
        try {
            return LocalTime.parse(value);
        } catch (DateTimeParseException exception) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "字段 " + field + " 的查询值必须是时间(HH:mm:ss)：" + value);
        }
    }

    /** 布尔值只接受 true/false，不做 Boolean.parseBoolean 那种"非 true 即 false"的宽容转换 */
    private static Boolean parseBoolean(String field, String value) {
        if ("true".equalsIgnoreCase(value)) {
            return Boolean.TRUE;
        }
        if ("false".equalsIgnoreCase(value)) {
            return Boolean.FALSE;
        }
        throw new BusinessException(ResultCode.BAD_REQUEST,
            "字段 " + field + " 的查询值必须是布尔值(true/false)：" + value);
    }

    private static BigDecimal parseDecimal(String field, String value) {
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException exception) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "字段 " + field + " 的查询值必须是数字：" + value);
        }
    }

    private static String text(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        String value = node.asText();
        return value == null || value.isBlank() ? null : value.trim();
    }
}
