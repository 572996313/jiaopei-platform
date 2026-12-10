package com.cornerstone.core.system.service.support;

import com.cornerstone.core.system.dto.DynamicSchema;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 数据库行 → 接口行的归一化。
 *
 * <p>列名转驼峰与前端列表的 prop 对齐；JSON 列在库里是字符串，接口返回数组/对象，
 * 前端 {@code type=tags} 等组件才能直接消费。</p>
 */
public final class DynamicRowSupport {

    private static final ObjectMapper JSON = new ObjectMapper();

    private DynamicRowSupport() {
    }

    /** 下划线转驼峰：created_at → createdAt。表结构的 prop 与接口行的键共用这一份实现。 */
    public static String toCamel(String name) {
        StringBuilder builder = new StringBuilder(name.length());
        boolean upperNext = false;
        for (int index = 0; index < name.length(); index++) {
            char current = name.charAt(index);
            if (current == '_') {
                upperNext = true;
                continue;
            }
            builder.append(upperNext ? Character.toUpperCase(current) : Character.toLowerCase(current));
            upperNext = false;
        }
        return builder.toString();
    }

    /** 归一化一整行：列名转驼峰，时间转 java.time，JSON 列解析成对象。 */
    public static Map<String, Object> normalizeRow(DynamicSchema schema, Map<String, Object> row) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : row.entrySet()) {
            Object value = normalizeValue(entry.getValue());
            // JSON 列在库里是字符串;接口返回数组/对象,前端 type=tags 等才能直接消费
            if (value instanceof String text && isJsonColumn(schema, entry.getKey())) {
                value = parseJsonOrKeep(text);
            }
            result.put(toCamel(entry.getKey()), value);
        }
        return result;
    }

    private static boolean isJsonColumn(DynamicSchema schema, String columnName) {
        return schema.columns().stream().anyMatch(column ->
            column.columnName().equalsIgnoreCase(columnName)
                && column.columnType() != null
                && column.columnType().toLowerCase(Locale.ROOT).startsWith("json"));
    }

    /** 解析失败保留原字符串:库里的 JSON 列理论上一定合法,解析失败时不让整条记录 500。 */
    private static Object parseJsonOrKeep(String text) {
        try {
            return JSON.convertValue(JSON.readTree(text), Object.class);
        } catch (JsonProcessingException | IllegalArgumentException ex) {
            return text;
        }
    }

    private static Object normalizeValue(Object value) {
        if (value instanceof Timestamp timestamp) {
            return timestamp.toLocalDateTime();
        }
        if (value instanceof java.sql.Date date) {
            return date.toLocalDate();
        }
        if (value instanceof java.sql.Time time) {
            return time.toLocalTime();
        }
        if (value instanceof byte[]) {
            return null;
        }
        return value;
    }
}
