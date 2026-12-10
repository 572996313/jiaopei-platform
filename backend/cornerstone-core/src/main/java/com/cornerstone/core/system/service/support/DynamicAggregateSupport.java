package com.cornerstone.core.system.service.support;

import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.system.dto.DynamicColumnView;
import com.cornerstone.core.system.dto.DynamicSchema;
import com.cornerstone.core.system.service.support.DynamicQuerySupport.QueryParts;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 表尾统计：按与分页查询相同的筛选条件，对全部记录另发一条聚合 SQL。
 *
 * <p>只接受配置列里的字段名（经表结构白名单解析）和 sum/avg 两种方式，
 * 且字段必须是数值列；不认识的字段、非法操作符直接 400，绝不把请求参数拼进 SQL。
 * 未请求聚合时返回 null，响应里省略 aggregates，存量调用方不受影响。</p>
 */
public final class DynamicAggregateSupport {

    private static final int MAX_AGGREGATE_FIELDS = 5;
    private static final ObjectMapper JSON = new ObjectMapper();

    private DynamicAggregateSupport() {
    }

    /**
     * 执行表尾统计。
     *
     * @return 键为请求里的字段名（与列表列 prop 对齐）的统计结果；未请求聚合时返回 null
     */
    public static Map<String, Object> aggregates(JdbcTemplate jdbcTemplate,
                                                 DynamicSchema schema,
                                                 String physicalTable,
                                                 QueryParts where,
                                                 String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        JsonNode array;
        try {
            array = JSON.readTree(raw);
        } catch (JsonProcessingException ex) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "aggregates 参数不是合法的 JSON 数组");
        }
        if (!array.isArray() || array.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "aggregates 参数必须是 JSON 数组");
        }
        if (array.size() > MAX_AGGREGATE_FIELDS) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "aggregates 最多支持 " + MAX_AGGREGATE_FIELDS + " 个统计字段");
        }

        List<String> selects = new ArrayList<>();
        List<String> fields = new ArrayList<>();
        List<String> aliases = new ArrayList<>();
        for (int i = 0; i < array.size(); i++) {
            JsonNode item = array.get(i);
            String field = item.path("field").asText("").trim();
            String op = item.path("op").asText("").trim().toLowerCase();
            if (field.isEmpty()) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "aggregates 第 " + (i + 1) + " 项缺少字段名");
            }
            if (!"sum".equals(op) && !"avg".equals(op)) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "字段 " + field + " 的统计方式不支持：" + op + "，可选 sum、avg");
            }
            DynamicColumnView column = schema.resolve(field)
                .orElseThrow(() -> new BusinessException(ResultCode.BAD_REQUEST,
                    "不支持的聚合字段：" + field));
            if (!"number".equals(column.dataType())) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "字段 " + field + " 不是数值列，不能做表尾统计");
            }
            String alias = "agg_" + i;
            selects.add(op.toUpperCase() + "(" + DynamicQuerySupport.quote(column.columnName()) + ") AS " + alias);
            fields.add(field);
            aliases.add(alias);
        }

        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
            "SELECT " + String.join(", ", selects)
                + " FROM " + DynamicQuerySupport.quote(physicalTable) + where.sql(),
            where.args().toArray());
        Map<String, Object> row = rows.isEmpty() ? Map.of() : rows.get(0);
        Map<String, Object> result = new LinkedHashMap<>();
        for (int i = 0; i < fields.size(); i++) {
            // 键用请求里的字段名（与列表列 prop 对齐），值取服务端生成的别名列
            result.put(fields.get(i), row.get(aliases.get(i)));
        }
        return result;
    }
}
