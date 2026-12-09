package com.cornerstone.core.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.cornerstone.core.auth.context.AuthContext;
import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.common.api.PageResult;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.config.MybatisPlusConfig;
import com.cornerstone.core.system.domain.entity.DynamicTableEntity;
import com.cornerstone.core.system.dto.DynamicColumnView;
import com.cornerstone.core.system.dto.DynamicSchema;
import com.cornerstone.core.system.mapper.DynamicTableMapper;
import com.cornerstone.core.system.service.DynamicDataService;
import com.cornerstone.core.system.service.DynamicSchemaService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 通用单表数据接口。
 *
 * <p>安全底线只有一条：<b>物理表名来自登记表，列名来自 INFORMATION_SCHEMA，
 * 请求参数只作为值以 ? 占位传入，永远不拼进 SQL</b>。除此之外没有表级权限，
 * 登记接口本身由 system:dynamic-table:manage 控制。</p>
 */
@Service
public class DynamicDataServiceImpl implements DynamicDataService {

    private static final String STATUS_ACTIVE = "active";
    private static final String STATUS_DISABLED = "disabled";
    private static final int MAX_PAGE_SIZE = 1000;
    private static final int MAX_SORT_FIELDS = 5;
    private static final int MAX_BATCH_DELETE = 500;

    private static final Pattern SAFE_IDENTIFIER = Pattern.compile("^[A-Za-z0-9_]+$");
    private static final ObjectMapper JSON = new ObjectMapper();

    /** 这些查询参数由接口自己消费，不作为字段筛选条件。 */
    private static final Set<String> RESERVED_PARAMS = Set.of(
        "page", "pageSize", "keyword", "sortField", "sortOrder", "sorts",
        "conditions", "keywordFields", "aggregates");

    private static final DateTimeFormatter SPACE_DATE_TIME =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final JdbcTemplate jdbcTemplate;
    private final DynamicTableMapper dynamicTableMapper;
    private final DynamicSchemaService dynamicSchemaService;

    @Autowired
    public DynamicDataServiceImpl(
        @Qualifier(MybatisPlusConfig.PRIMARY_DS) DataSource primaryDataSource,
        DynamicTableMapper dynamicTableMapper,
        DynamicSchemaService dynamicSchemaService) {
        this(new JdbcTemplate(primaryDataSource), dynamicTableMapper, dynamicSchemaService);
    }

    /** 单测用：直接注入 JdbcTemplate，便于校验生成的 SQL 与参数。 */
    DynamicDataServiceImpl(JdbcTemplate jdbcTemplate,
                           DynamicTableMapper dynamicTableMapper,
                           DynamicSchemaService dynamicSchemaService) {
        this.jdbcTemplate = jdbcTemplate;
        this.dynamicTableMapper = dynamicTableMapper;
        this.dynamicSchemaService = dynamicSchemaService;
    }

    // ------------------------------------------------------------------ 查询

    @Override
    public PageResult<Map<String, Object>> page(String tableCode, Map<String, String> params) {
        TableContext context = requireTable(tableCode);
        Map<String, String> query = params == null ? Map.of() : params;
        int pageNo = positiveInt(query.get("page"), 1, Integer.MAX_VALUE);
        int pageSize = positiveInt(query.get("pageSize"), 20, MAX_PAGE_SIZE);

        QueryParts where = buildWhere(context.schema(), query);
        String select = "SELECT " + selectList(context.schema())
            + " FROM " + quote(context.table().getPhysicalTable()) + where.sql();
        String orderBy = buildOrderBy(context.schema(), query);

        List<Object> pageArgs = new ArrayList<>(where.args());
        pageArgs.add(pageSize);
        pageArgs.add((long) (pageNo - 1) * pageSize);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
            select + orderBy + " LIMIT ? OFFSET ?", pageArgs.toArray());

        Long total = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM " + quote(context.table().getPhysicalTable()) + where.sql(),
            Long.class, where.args().toArray());

        List<Map<String, Object>> records = rows.stream()
            .map(row -> normalizeRow(context.schema(), row))
            .toList();
        return new PageResult<>(records, total == null ? 0 : total, pageNo, pageSize,
            aggregates(context, where, query.get("aggregates")));
    }

    /**
     * 表尾统计：按与分页查询相同的筛选条件，对全部记录另发一条聚合 SQL。
     *
     * <p>只接受配置列里的字段名（经表结构白名单解析）和 sum/avg 两种方式，
     * 且字段必须是数值列；不认识的字段、非法操作符直接 400，绝不把请求参数拼进 SQL。
     * 未请求聚合时返回 null，响应里省略 aggregates，存量调用方不受影响。</p>
     */
    private Map<String, Object> aggregates(TableContext context, QueryParts where, String raw) {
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
        if (array.size() > 5) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "aggregates 最多支持 5 个统计字段");
        }

        DynamicSchema schema = context.schema();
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
            selects.add(op.toUpperCase() + "(" + quote(column.columnName()) + ") AS " + alias);
            fields.add(field);
            aliases.add(alias);
        }

        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
            "SELECT " + String.join(", ", selects)
                + " FROM " + quote(context.table().getPhysicalTable()) + where.sql(),
            where.args().toArray());
        Map<String, Object> row = rows.isEmpty() ? Map.of() : rows.get(0);
        Map<String, Object> result = new LinkedHashMap<>();
        for (int i = 0; i < fields.size(); i++) {
            // 键用请求里的字段名（与列表列 prop 对齐），值取服务端生成的别名列
            result.put(fields.get(i), row.get(aliases.get(i)));
        }
        return result;
    }

    @Override
    public Map<String, Object> getById(String tableCode, Long id) {
        TableContext context = requireTable(tableCode);
        Map<String, Object> row = findRow(context, id);
        if (row == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "记录不存在：" + id);
        }
        return normalizeRow(context.schema(), row);
    }

    // ------------------------------------------------------------------ 写入

    @Override
    @Transactional
    public Map<String, Object> create(String tableCode, Map<String, Object> payload) {
        TableContext context = requireTable(tableCode);
        DynamicSchema schema = context.schema();
        Map<String, Object> input = payload == null ? Map.of() : payload;
        Long userId = currentUserId();
        Long institutionId = currentInstitutionId();
        LocalDateTime now = LocalDateTime.now();

        String status = input.containsKey("status") ? parseStatus(input.get("status")) : STATUS_ACTIVE;
        Map<String, Object> values = new LinkedHashMap<>();
        collectWritableValues(schema, input, values);

        if (schema.hasColumn("institution_id")) {
            putInstitutionValue(schema, values, institutionId);
        }
        for (DynamicColumnView column : schema.writableColumns()) {
            if (!column.nullable() && !column.hasDefault() && !column.autoIncrement()
                && !values.containsKey(column.columnName())) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "字段「" + column.label() + "」不能为空");
            }
        }

        long newId = IdWorker.getId();
        values.put("id", newId);
        values.put("status", status);
        values.put("created_at", now);
        values.put("created_by", userId);
        values.put("updated_at", now);
        values.put("updated_by", userId);
        values.put("deleted", 0);
        applyStatusAudit(values, status, now, userId);

        insert(context, values);
        return getById(tableCode, newId);
    }

    @Override
    @Transactional
    public Map<String, Object> update(String tableCode, Long id, Map<String, Object> payload) {
        TableContext context = requireTable(tableCode);
        DynamicSchema schema = context.schema();
        Map<String, Object> existing = findRow(context, id);
        if (existing == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "记录不存在：" + id);
        }

        Map<String, Object> input = payload == null ? Map.of() : payload;
        Long userId = currentUserId();
        LocalDateTime now = LocalDateTime.now();
        Map<String, Object> values = new LinkedHashMap<>();
        collectWritableValues(schema, input, values);

        if (input.containsKey("status")) {
            String newStatus = parseStatus(input.get("status"));
            String currentStatus = existing.get("status") == null ? "" : String.valueOf(existing.get("status"));
            if (!newStatus.equals(currentStatus)) {
                values.put("status", newStatus);
                applyStatusAudit(values, newStatus, now, userId);
            }
        }

        values.put("updated_at", now);
        values.put("updated_by", userId);
        updateRow(context, id, values);
        return getById(tableCode, id);
    }

    @Override
    @Transactional
    public void delete(String tableCode, Long id) {
        TableContext context = requireTable(tableCode);
        if (findRow(context, id) == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "记录不存在：" + id);
        }
        Long userId = currentUserId();
        LocalDateTime now = LocalDateTime.now();
        jdbcTemplate.update("UPDATE " + quote(context.table().getPhysicalTable())
                + " SET `deleted` = 1, `deleted_at` = ?, `deleted_by` = ?, `updated_at` = ?, `updated_by` = ?"
                + " WHERE `id` = ? AND `deleted` = 0",
            now, userId, now, userId, id);
    }

    @Override
    @Transactional
    public int batchDelete(String tableCode, List<String> ids) {
        TableContext context = requireTable(tableCode);
        List<Long> parsed = parseIds(ids);
        if (parsed.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "请选择要删除的记录");
        }
        if (parsed.size() > MAX_BATCH_DELETE) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "单次最多删除 " + MAX_BATCH_DELETE + " 条记录");
        }
        Long userId = currentUserId();
        LocalDateTime now = LocalDateTime.now();
        String placeholders = parsed.stream().map(item -> "?").collect(Collectors.joining(", "));
        List<Object> args = new ArrayList<>();
        args.add(now);
        args.add(userId);
        args.add(now);
        args.add(userId);
        args.addAll(parsed);
        return jdbcTemplate.update("UPDATE " + quote(context.table().getPhysicalTable())
                + " SET `deleted` = 1, `deleted_at` = ?, `deleted_by` = ?, `updated_at` = ?, `updated_by` = ?"
                + " WHERE `id` IN (" + placeholders + ") AND `deleted` = 0",
            args.toArray());
    }

    @Override
    @Transactional
    public Map<String, Object> updateStatus(String tableCode, Long id, String status) {
        TableContext context = requireTable(tableCode);
        String normalized = parseStatus(status);
        if (findRow(context, id) == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "记录不存在：" + id);
        }
        Long userId = currentUserId();
        LocalDateTime now = LocalDateTime.now();
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("status", normalized);
        applyStatusAudit(values, normalized, now, userId);
        values.put("updated_at", now);
        values.put("updated_by", userId);
        updateRow(context, id, values);
        return getById(tableCode, id);
    }

    // ------------------------------------------------------------------ SQL 组装

    private QueryParts buildWhere(DynamicSchema schema, Map<String, String> params) {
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

    private String buildOrderBy(DynamicSchema schema, Map<String, String> params) {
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

    private List<String> parseSorts(DynamicSchema schema, String sorts) {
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

    private DynamicColumnView requireFilterColumn(DynamicSchema schema, String field) {
        DynamicColumnView column = schema.resolve(field).orElseThrow(() ->
            new BusinessException(ResultCode.BAD_REQUEST, "不支持的筛选字段：" + field));
        if (!column.filterable()) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "字段「" + column.label() + "」不能作为筛选条件");
        }
        return column;
    }

    private DynamicColumnView requireSortColumn(DynamicSchema schema, String field) {
        DynamicColumnView column = schema.resolve(field).orElseThrow(() ->
            new BusinessException(ResultCode.BAD_REQUEST, "不支持的排序字段：" + field));
        if (!column.sortable()) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "字段「" + column.label() + "」不能排序");
        }
        return column;
    }

    private Object coerceFilter(DynamicColumnView column, String value) {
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

    // ------------------------------------------------------------------ payload 处理

    private void collectWritableValues(DynamicSchema schema,
                                       Map<String, Object> input,
                                       Map<String, Object> values) {
        for (Map.Entry<String, Object> entry : input.entrySet()) {
            String key = entry.getKey();
            if ("status".equals(key)) {
                continue;
            }
            DynamicColumnView column = schema.resolve(key).orElseThrow(() ->
                new BusinessException(ResultCode.BAD_REQUEST, "不支持的字段：" + key));
            if (!column.writable()) {
                // 系统托管列（id/审计/删除）传了也忽略，值只能由接口维护
                continue;
            }
            if ("institution_id".equalsIgnoreCase(column.columnName())) {
                // 机构列只认登录态，不信前端
                continue;
            }
            Object value = coerceValue(column, entry.getValue());
            if (value == null && !column.nullable()) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "字段「" + column.label() + "」不能为空");
            }
            values.put(column.columnName(), value);
        }
    }

    private Object coerceValue(DynamicColumnView column, Object raw) {
        if (raw == null) {
            return null;
        }
        if (raw instanceof String text && text.isEmpty()) {
            return null;
        }
        return switch (column.dataType()) {
            case "text" -> coerceText(column, raw);
            case "number" -> coerceNumber(column, raw);
            case "boolean" -> coerceBoolean(column, raw);
            case "date" -> coerceDate(column, raw);
            case "datetime" -> coerceDateTime(column, raw);
            default -> throw new BusinessException(ResultCode.BAD_REQUEST,
                "字段「" + column.label() + "」不支持写入");
        };
    }

    private Object coerceText(DynamicColumnView column, Object raw) {
        String value;
        if (raw instanceof Map<?, ?> || raw instanceof List<?>) {
            try {
                value = JSON.writeValueAsString(raw);
            } catch (JsonProcessingException ex) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "字段「" + column.label() + "」不是有效的 JSON");
            }
        } else {
            value = String.valueOf(raw);
        }
        if (column.maxLength() != null && value.length() > column.maxLength()) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "字段「" + column.label() + "」长度不能超过 " + column.maxLength() + " 个字符");
        }
        return value;
    }

    private Object coerceNumber(DynamicColumnView column, Object raw) {
        if (raw instanceof Number number) {
            return number;
        }
        try {
            return new BigDecimal(String.valueOf(raw).trim());
        } catch (NumberFormatException ex) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "字段「" + column.label() + "」必须是数字");
        }
    }

    private Object coerceBoolean(DynamicColumnView column, Object raw) {
        if (raw instanceof Boolean bool) {
            return bool;
        }
        if (raw instanceof Number number) {
            return number.intValue() != 0;
        }
        String value = String.valueOf(raw).trim();
        if ("true".equalsIgnoreCase(value) || "1".equals(value) || "是".equals(value)) {
            return true;
        }
        if ("false".equalsIgnoreCase(value) || "0".equals(value) || "否".equals(value)) {
            return false;
        }
        throw new BusinessException(ResultCode.BAD_REQUEST,
            "字段「" + column.label() + "」必须是是/否");
    }

    private Object coerceDate(DynamicColumnView column, Object raw) {
        if (raw instanceof LocalDate date) {
            return date;
        }
        try {
            return LocalDate.parse(String.valueOf(raw).trim());
        } catch (DateTimeParseException ex) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "字段「" + column.label() + "」必须是 yyyy-MM-dd 格式的日期");
        }
    }

    private Object coerceDateTime(DynamicColumnView column, Object raw) {
        if (raw instanceof LocalDateTime dateTime) {
            return dateTime;
        }
        try {
            return parseDateTime(String.valueOf(raw).trim());
        } catch (DateTimeParseException ex) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "字段「" + column.label() + "」必须是 yyyy-MM-dd HH:mm:ss 格式的时间");
        }
    }

    private LocalDateTime parseDateTime(String value) {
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

    private boolean parseBoolean(String value) {
        if ("true".equalsIgnoreCase(value) || "1".equals(value) || "是".equals(value)) {
            return true;
        }
        if ("false".equalsIgnoreCase(value) || "0".equals(value) || "否".equals(value)) {
            return false;
        }
        throw new BusinessException(ResultCode.BAD_REQUEST, "布尔筛选值必须是 true/false 或 1/0");
    }

    private String parseStatus(Object raw) {
        String status = raw == null ? "" : String.valueOf(raw).trim();
        if (!STATUS_ACTIVE.equals(status) && !STATUS_DISABLED.equals(status)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "状态只能是 active 或 disabled");
        }
        return status;
    }

    private void applyStatusAudit(Map<String, Object> values,
                                  String status,
                                  LocalDateTime now,
                                  Long userId) {
        if (STATUS_ACTIVE.equals(status)) {
            values.put("enabled_at", now);
            values.put("enabled_by", userId);
        } else {
            values.put("disabled_at", now);
            values.put("disabled_by", userId);
        }
    }

    private void putInstitutionValue(DynamicSchema schema,
                                     Map<String, Object> values,
                                     Long institutionId) {
        if (institutionId != null) {
            values.put("institution_id", institutionId);
            return;
        }
        DynamicColumnView column = schema.resolve("institutionId").orElse(null);
        if (column != null && !column.nullable()) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "当前账号没有归属机构，无法写入带 institution_id 的动态表");
        }
    }

    // ------------------------------------------------------------------ 基础操作

    private TableContext requireTable(String tableCode) {
        String code = trimToNull(tableCode);
        if (code == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "表编码不能为空");
        }
        DynamicTableEntity table = dynamicTableMapper.selectOne(
            new LambdaQueryWrapper<DynamicTableEntity>()
                .eq(DynamicTableEntity::getTableCode, code));
        if (table == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "动态表不存在：" + code);
        }
        if (!STATUS_ACTIVE.equals(table.getStatus())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "动态表已停用：" + code);
        }
        DynamicSchema schema = dynamicSchemaService.schema(table.getPhysicalTable());
        return new TableContext(table, schema);
    }

    private Map<String, Object> findRow(TableContext context, Long id) {
        if (id == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "记录ID不能为空");
        }
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
            "SELECT " + selectList(context.schema())
                + " FROM " + quote(context.table().getPhysicalTable())
                + " WHERE `id` = ? AND `deleted` = 0", id);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private void insert(TableContext context, Map<String, Object> values) {
        String columns = values.keySet().stream().map(this::quote).collect(Collectors.joining(", "));
        String placeholders = values.keySet().stream().map(key -> "?").collect(Collectors.joining(", "));
        jdbcTemplate.update("INSERT INTO " + quote(context.table().getPhysicalTable())
                + " (" + columns + ") VALUES (" + placeholders + ")",
            values.values().toArray());
    }

    private void updateRow(TableContext context, Long id, Map<String, Object> values) {
        String setClause = values.keySet().stream()
            .map(key -> quote(key) + " = ?")
            .collect(Collectors.joining(", "));
        List<Object> args = new ArrayList<>(values.values());
        args.add(id);
        int updated = jdbcTemplate.update("UPDATE " + quote(context.table().getPhysicalTable())
                + " SET " + setClause + " WHERE `id` = ? AND `deleted` = 0",
            args.toArray());
        if (updated == 0) {
            throw new BusinessException(ResultCode.NOT_FOUND, "记录不存在：" + id);
        }
    }

    private String selectList(DynamicSchema schema) {
        return schema.supportedColumns().stream()
            .map(column -> quote(column.columnName()))
            .collect(Collectors.joining(", "));
    }

    private String quote(String identifier) {
        if (identifier == null || !SAFE_IDENTIFIER.matcher(identifier).matches()) {
            throw new BusinessException(ResultCode.INTERNAL_ERROR,
                "动态表名或列名包含不支持的字符：" + identifier);
        }
        return "`" + identifier + "`";
    }

    private Map<String, Object> normalizeRow(DynamicSchema schema, Map<String, Object> row) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : row.entrySet()) {
            Object value = normalizeValue(entry.getValue());
            // JSON 列在库里是字符串;接口返回数组/对象,前端 type=tags 等才能直接消费
            if (value instanceof String text && isJsonColumn(schema, entry.getKey())) {
                value = parseJsonOrKeep(text);
            }
            result.put(DynamicSchemaServiceImpl.toCamel(entry.getKey()), value);
        }
        return result;
    }

    private boolean isJsonColumn(DynamicSchema schema, String columnName) {
        return schema.columns().stream().anyMatch(column ->
            column.columnName().equalsIgnoreCase(columnName)
                && column.columnType() != null
                && column.columnType().toLowerCase(Locale.ROOT).startsWith("json"));
    }

    /** 解析失败保留原字符串:库里的 JSON 列理论上一定合法,解析失败时不让整条记录 500。 */
    private Object parseJsonOrKeep(String text) {
        try {
            return JSON.convertValue(JSON.readTree(text), Object.class);
        } catch (JsonProcessingException | IllegalArgumentException ex) {
            return text;
        }
    }

    private Object normalizeValue(Object value) {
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

    private List<Long> parseIds(List<String> ids) {
        if (ids == null) {
            return List.of();
        }
        return ids.stream()
            .filter(Objects::nonNull)
            .map(String::trim)
            .filter(value -> !value.isEmpty())
            .map(value -> {
                try {
                    return Long.parseLong(value);
                } catch (NumberFormatException ex) {
                    throw new BusinessException(ResultCode.BAD_REQUEST, "记录ID格式不正确：" + value);
                }
            })
            .distinct()
            .toList();
    }

    private int positiveInt(String raw, int defaultValue, int max) {
        String value = trimToNull(raw);
        if (value == null) {
            return defaultValue;
        }
        try {
            int parsed = Integer.parseInt(value);
            if (parsed < 1) {
                throw new NumberFormatException();
            }
            return Math.min(parsed, max);
        } catch (NumberFormatException ex) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "分页参数必须是正整数");
        }
    }

    private Long currentUserId() {
        AuthenticatedUser user = AuthContext.requireUser();
        return user.userId();
    }

    private Long currentInstitutionId() {
        AuthenticatedUser user = AuthContext.requireUser();
        return user.orgId();
    }

    private static boolean isComparable(String dataType) {
        return "number".equals(dataType) || "date".equals(dataType) || "datetime".equals(dataType);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private record TableContext(DynamicTableEntity table, DynamicSchema schema) {
    }

    private record QueryParts(String sql, List<Object> args) {
    }
}
