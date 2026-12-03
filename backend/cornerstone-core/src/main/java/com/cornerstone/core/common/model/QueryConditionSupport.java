package com.cornerstone.core.common.model;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BiConsumer;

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

    /** 与消息事件条件同一套词表：用户口语的 like 对应 contains，不另造同义词 */
    private static final Set<String> ALL_OPERATORS =
        Set.of("eq", "ne", "gt", "gte", "lt", "lte", "contains", "in");

    private QueryConditionSupport() {
    }

    /** 字段值的比较类型，决定入参如何解析成列可比较的值 */
    public enum ValueType {
        STRING,
        LONG,
        LOCAL_DATE
    }

    /**
     * 单个可查字段的规格。
     *
     * @param column    同表列；联表/子查询条件传 null，由 custom 实现
     * @param operators 该字段允许的操作符
     * @param valueType 值类型
     * @param custom    自定义条件（联表、子查询），非 null 时忽略 column 与内置操作符实现
     */
    public record FieldSpec<T>(SFunction<T, ?> column,
                               Set<String> operators,
                               ValueType valueType,
                               BiConsumer<LambdaQueryWrapper<T>, Condition> custom) {

        /** 同表列字段 */
        public static <T> FieldSpec<T> column(SFunction<T, ?> column, ValueType valueType,
                                              String... operators) {
            return new FieldSpec<>(column, Set.of(operators), valueType, null);
        }

        /** 联表/子查询字段：SQL 片段写死在服务端，值用 {0}/{1} 绑定 */
        public static <T> FieldSpec<T> custom(ValueType valueType,
                                              BiConsumer<LambdaQueryWrapper<T>, Condition> custom,
                                              String... operators) {
            return new FieldSpec<>(null, Set.of(operators), valueType, custom);
        }
    }

    /**
     * 已校验的一条条件。value 是单值（eq/ne/gt/gte/lt/lte/contains），
     * values 是 {@code in} 的取值列表，二者按 op 只有一个有值。
     */
    public record Condition(String field, String op, String value, List<String> values) {
    }

    /**
     * 按白名单把 conditions 追加到查询条件上。
     *
     * @param conditionsJson 客户端传入的 JSON 字符串，null/空白表示无条件
     * @param specs          本接口声明的可查字段，键为前端字段名
     */
    public static <T> void apply(LambdaQueryWrapper<T> wrapper, String conditionsJson,
                                 Map<String, FieldSpec<T>> specs) {
        if (conditionsJson == null || conditionsJson.isBlank()) {
            return;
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
        for (JsonNode node : array) {
            applyOne(wrapper, node, specs);
        }
    }

    /** LIKE 转义：反斜杠、百分号、下划线按字面量匹配，避免用户输入被当成通配符 */
    public static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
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

    private static <T> void applyOne(LambdaQueryWrapper<T> wrapper, JsonNode node,
                                     Map<String, FieldSpec<T>> specs) {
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

        Condition condition = buildCondition(field, op, node, spec.valueType());
        if (spec.custom() != null) {
            spec.custom().accept(wrapper, condition);
            return;
        }
        applyBuiltIn(wrapper, spec.column(), condition, spec.valueType());
    }

    private static Condition buildCondition(String field, String op, JsonNode node, ValueType valueType) {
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
                if (valueType == ValueType.LONG) {
                    parseLong(field, value);
                } else if (valueType == ValueType.LOCAL_DATE) {
                    // in 的日期值也要在这里先解析：留到绑定阶段会抛未包装的 DateTimeParseException（500）
                    parseDate(field, value);
                }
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
        if (valueType == ValueType.LONG) {
            parseLong(field, value);
        } else if (valueType == ValueType.LOCAL_DATE) {
            parseDate(field, value);
        }
        return new Condition(field, op, value, null);
    }

    private static <T> void applyBuiltIn(LambdaQueryWrapper<T> wrapper, SFunction<T, ?> column,
                                         Condition condition, ValueType valueType) {
        String op = condition.op();
        if ("in".equals(op)) {
            // in 的取值已按值类型校验过，按列类型绑定后交给 MyBatis-Plus
            wrapper.in(column, switch (valueType) {
                case LONG -> condition.values().stream().map(Long::valueOf).toList();
                case LOCAL_DATE -> condition.values().stream().map(LocalDate::parse).toList();
                case STRING -> condition.values();
            });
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

    /**
     * 单值按字段声明的值类型转换：日期列要传 LocalDate，数字列要传 Long，
     * 否则 JDBC 驱动按字符串比较会得出错误结果（日期尤其明显）。
     * 解析失败在 buildCondition 阶段已拦截，这里不会抛异常。
     */
    private static Object typedValue(String value, ValueType valueType) {
        return switch (valueType) {
            case LONG -> Long.valueOf(value);
            case LOCAL_DATE -> LocalDate.parse(value);
            case STRING -> value;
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

    private static String text(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        String value = node.asText();
        return value == null || value.isBlank() ? null : value.trim();
    }
}
