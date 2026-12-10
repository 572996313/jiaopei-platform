package com.cornerstone.core.system.service.support;

import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.system.dto.DynamicColumnView;
import com.cornerstone.core.system.dto.DynamicSchema;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 查询 SQL 的组装：筛选条件、排序、标识符引用。
 *
 * <p>安全底线都在这里：列名一律来自 {@link DynamicSchema} 解析出的真实列，
 * 再经 {@link #quote(String)} 校验后加反引号；请求参数只作为值以 {@code ?} 占位传入。</p>
 */
public final class DynamicQuerySupport {

    private static final int MAX_SORT_FIELDS = 5;

    private static final Pattern SAFE_IDENTIFIER = Pattern.compile("^[A-Za-z0-9_]+$");
    private static final ObjectMapper JSON = new ObjectMapper();

    /** 这些查询参数由接口自己消费，不作为字段筛选条件。 */
    private static final Set<String> RESERVED_PARAMS = Set.of(
        "page", "pageSize", "keyword", "sortField", "sortOrder", "sorts",
        "conditions", "keywordFields", "aggregates");

    private static final DateTimeFormatter SPACE_DATE_TIME =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private DynamicQuerySupport() {
    }

    /** 拼 {@code WHERE} 片段及其参数，恒带逻辑删除条件。 */
    public static QueryParts buildWhere(DynamicSchema schema, Map<String, String> params) {
        StringBuilder where = new StringBuilder(" WHERE `deleted` = 0");
        List<Object> args = new ArrayList<>();

        String keyword = trimToNull(params.get("keyword"));
        if (keyword != null) {
            List<DynamicColumnView> textColumns = schema.searchableColumns();
            if (!textColumns.isEmpty()) {
                where.append(" AND (");
                for (int index = 0; index < textColumns.size(); index++) {
                    if (index > 0) {
                        where.append(" OR ");
                    }
                    where.append(quote(textColumns.get(index).columnName()))
                        .append(" LIKE CONCAT('%', ?, '%')");
                    args.add(keyword);
                }
                where.append(")");
            }
        }

        for (Map.Entry<String, String> entry : params.entrySet()) {
            String key = entry.getKey();
            if (RESERVED_PARAMS.contains(key)) {
                continue;
            }
            String value = trimToNull(entry.getValue());
            if (value == null) {
                continue;
            }
            if (key.endsWith("Gte") || key.endsWith("Lte")) {
                boolean greaterOrEqual = key.endsWith("Gte");
                String field = key.substring(0, key.length() - 3);
                DynamicColumnView column = requireFilterColumn(schema, field);
                if (!isComparable(column.dataType())) {
                    throw new BusinessException(ResultCode.BAD_REQUEST,
                        "字段「" + column.label() + "」不支持区间筛选");
                }
                where.append(" AND ").append(quote(column.columnName()))
                    .append(greaterOrEqual ? " >= ?" : " <= ?");
                args.add(coerceFilter(column, value));
            } else {
                DynamicColumnView column = requireFilterColumn(schema, key);
                where.append(" AND ").append(quote(column.columnName())).append(" = ?");
                args.add(coerceFilter(column, value));
            }
        }
        return new QueryParts(where.toString(), args);
    }

    /** 拼 {@code ORDER BY} 片段；默认按创建时间倒序，并恒补 id 兜底稳定排序。 */
    public static String buildOrderBy(DynamicSchema schema, Map<String, String> params) {
        List<String> orders = new ArrayList<>();
        String sorts = trimToNull(params.get("sorts"));
        if (sorts != null) {
            orders.addAll(parseSorts(schema, sorts));
        } else {
            String sortField = trimToNull(params.get("sortField"));
            if (sortField != null) {
                DynamicColumnView column = requireSortColumn(schema, sortField);
                String direction = "desc".equalsIgnoreCase(trimToNull(params.get("sortOrder")))
                    ? " DESC" : " ASC";
                orders.add(quote(column.columnName()) + direction);
            }
        }

        if (orders.isEmpty()) {
            schema.resolve("createdAt").ifPresent(column ->
                orders.add(quote(column.columnName()) + " DESC"));
        }
        boolean hasIdOrder = orders.stream().anyMatch(order -> order.startsWith(quote("id")));
        if (!hasIdOrder) {
            schema.resolve("id").ifPresent(column -> orders.add(quote(column.columnName()) + " DESC"));
        }
        return orders.isEmpty() ? "" : " ORDER BY " + String.join(", ", orders);
    }

    private static List<String> parseSorts(DynamicSchema schema, String sorts) {
        try {
            JsonNode node = JSON.readTree(sorts);
            if (node == null || !node.isArray()) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "排序参数必须是 JSON 数组");
            }
            List<String> orders = new ArrayList<>();
            int count = 0;
            for (JsonNode item : node) {
                if (count >= MAX_SORT_FIELDS) {
                    break;
                }
                String field = item.path("field").asText("");
                if (field.isBlank()) {
                    continue;
                }
                count++;
                DynamicColumnView column = requireSortColumn(schema, field);
                String direction = "desc".equalsIgnoreCase(item.path("order").asText("asc"))
                    ? " DESC" : " ASC";
                orders.add(quote(column.columnName()) + direction);
            }
            return orders;
        } catch (JsonProcessingException ex) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "排序参数格式不正确");
        }
    }

    private static DynamicColumnView requireFilterColumn(DynamicSchema schema, String field) {
        DynamicColumnView column = schema.resolve(field).orElseThrow(() ->
            new BusinessException(ResultCode.BAD_REQUEST, "不支持的筛选字段：" + field));
        if (!column.filterable()) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "字段「" + column.label() + "」不能作为筛选条件");
        }
        return column;
    }

    private static DynamicColumnView requireSortColumn(DynamicSchema schema, String field) {
        DynamicColumnView column = schema.resolve(field).orElseThrow(() ->
            new BusinessException(ResultCode.BAD_REQUEST, "不支持的排序字段：" + field));
        if (!column.sortable()) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "字段「" + column.label() + "」不能排序");
        }
        return column;
    }

    private static Object coerceFilter(DynamicColumnView column, String value) {
        try {
            return switch (column.dataType()) {
                case "number" -> new BigDecimal(value);
                case "date" -> LocalDate.parse(value);
                case "datetime" -> parseDateTime(value);
                case "boolean" -> parseBoolean(value);
                default -> value;
            };
        } catch (NumberFormatException ex) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "字段「" + column.label() + "」筛选值不是有效数字：" + value);
        } catch (DateTimeParseException ex) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "字段「" + column.label() + "」筛选值不是有效日期：" + value);
        }
    }

    /** 可写进 SELECT 的列：只取表结构认定支持的列。 */
    public static String selectList(DynamicSchema schema) {
        return schema.supportedColumns().stream()
            .map(column -> quote(column.columnName()))
            .collect(Collectors.joining(", "));
    }

    /** 标识符校验后加反引号：物理表名/列名只允许字母、数字和下划线。 */
    public static String quote(String identifier) {
        if (identifier == null || !SAFE_IDENTIFIER.matcher(identifier).matches()) {
            throw new BusinessException(ResultCode.INTERNAL_ERROR,
                "动态表名或列名包含不支持的字符：" + identifier);
        }
        return "`" + identifier + "`";
    }

    /** 解析 yyyy-MM-dd HH:mm:ss、ISO 时间或纯日期，纯日期取当天零点。 */
    public static LocalDateTime parseDateTime(String value) {
        try {
            return LocalDateTime.parse(value);
        } catch (DateTimeParseException ignored) {
            // 继续尝试空格分隔的常见格式
        }
        try {
            return LocalDateTime.parse(value, SPACE_DATE_TIME);
        } catch (DateTimeParseException ignored) {
            // 继续尝试只有日期的写法
        }
        return LocalDate.parse(value).atStartOfDay();
    }

    private static boolean parseBoolean(String value) {
        if ("true".equalsIgnoreCase(value) || "1".equals(value) || "是".equals(value)) {
            return true;
        }
        if ("false".equalsIgnoreCase(value) || "0".equals(value) || "否".equals(value)) {
            return false;
        }
        throw new BusinessException(ResultCode.BAD_REQUEST, "布尔筛选值必须是 true/false 或 1/0");
    }

    private static boolean isComparable(String dataType) {
        return "number".equals(dataType) || "date".equals(dataType) || "datetime".equals(dataType);
    }

    public static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /** 一段 SQL 片段与对应的参数，二者必须成对使用。 */
    public record QueryParts(String sql, List<Object> args) {
    }
}
