package com.cornerstone.core.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.cornerstone.core.auth.context.AuthContext;
import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.auth.scope.DataScopeApplier;
import com.cornerstone.core.auth.scope.DataScopeResourceRegistry;
import com.cornerstone.core.common.api.PageResult;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.status.CommonStatus;
import com.cornerstone.core.config.MybatisPlusConfig;
import com.cornerstone.core.system.domain.entity.DynamicTableEntity;
import com.cornerstone.core.system.dto.DynamicColumnView;
import com.cornerstone.core.system.dto.DynamicSchema;
import com.cornerstone.core.system.mapper.DynamicTableMapper;
import com.cornerstone.core.system.service.DynamicDataService;
import com.cornerstone.core.system.service.DynamicSchemaService;
import com.cornerstone.core.system.service.support.DynamicAggregateSupport;
import com.cornerstone.core.system.service.support.DynamicQuerySupport;
import com.cornerstone.core.system.service.support.DynamicQuerySupport.QueryParts;
import com.cornerstone.core.system.service.support.DynamicRowSupport;
import com.cornerstone.core.system.service.support.DynamicValueSupport;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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
 *
 * <p>本类只做编排与读写：条件/排序组装在 {@link DynamicQuerySupport}，
 * payload 校验在 {@link DynamicValueSupport}，行归一化在 {@link DynamicRowSupport}，
 * 表尾统计在 {@link DynamicAggregateSupport}。</p>
 */
@Service
public class DynamicDataServiceImpl implements DynamicDataService {

    private static final int MAX_PAGE_SIZE = 1000;
    private static final int MAX_BATCH_DELETE = 500;

    private final JdbcTemplate jdbcTemplate;
    private final DynamicTableMapper dynamicTableMapper;
    private final DynamicSchemaService dynamicSchemaService;
    private final DataScopeResourceRegistry dataScopeResourceRegistry;
    private final DataScopeApplier dataScopeApplier;

    @Autowired
    public DynamicDataServiceImpl(
        @Qualifier(MybatisPlusConfig.PRIMARY_DS) DataSource primaryDataSource,
        DynamicTableMapper dynamicTableMapper,
        DynamicSchemaService dynamicSchemaService,
        DataScopeResourceRegistry dataScopeResourceRegistry,
        DataScopeApplier dataScopeApplier) {
        this(new JdbcTemplate(primaryDataSource), dynamicTableMapper, dynamicSchemaService,
            dataScopeResourceRegistry, dataScopeApplier);
    }

    /** 单测用：直接注入 JdbcTemplate，便于校验生成的 SQL 与参数。 */
    DynamicDataServiceImpl(JdbcTemplate jdbcTemplate,
                           DynamicTableMapper dynamicTableMapper,
                           DynamicSchemaService dynamicSchemaService,
                           DataScopeResourceRegistry dataScopeResourceRegistry,
                           DataScopeApplier dataScopeApplier) {
        this.jdbcTemplate = jdbcTemplate;
        this.dynamicTableMapper = dynamicTableMapper;
        this.dynamicSchemaService = dynamicSchemaService;
        this.dataScopeResourceRegistry = dataScopeResourceRegistry;
        this.dataScopeApplier = dataScopeApplier;
    }

    // ------------------------------------------------------------------ 查询

    @Override
    public PageResult<Map<String, Object>> page(String tableCode, Map<String, String> params) {
        TableContext context = requireTable(tableCode);
        Map<String, String> query = params == null ? Map.of() : params;
        int pageNo = positiveInt(query.get("page"), 1, Integer.MAX_VALUE);
        int pageSize = positiveInt(query.get("pageSize"), 20, MAX_PAGE_SIZE);

        QueryParts where = scopedWhere(context, DynamicQuerySupport.buildWhere(context.schema(), query));
        String select = "SELECT " + DynamicQuerySupport.selectList(context.schema())
            + " FROM " + DynamicQuerySupport.quote(context.table().getPhysicalTable()) + where.sql();
        String orderBy = DynamicQuerySupport.buildOrderBy(context.schema(), query);

        List<Object> pageArgs = new ArrayList<>(where.args());
        pageArgs.add(pageSize);
        pageArgs.add((long) (pageNo - 1) * pageSize);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
            select + orderBy + " LIMIT ? OFFSET ?", pageArgs.toArray());

        Long total = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM " + DynamicQuerySupport.quote(context.table().getPhysicalTable()) + where.sql(),
            Long.class, where.args().toArray());

        List<Map<String, Object>> records = rows.stream()
            .map(row -> DynamicRowSupport.normalizeRow(context.schema(), row))
            .toList();
        return new PageResult<>(records, total == null ? 0 : total, pageNo, pageSize,
            DynamicAggregateSupport.aggregates(jdbcTemplate, context.schema(),
                context.table().getPhysicalTable(), where, query.get("aggregates")));
    }

    @Override
    public Map<String, Object> getById(String tableCode, Long id) {
        TableContext context = requireTable(tableCode);
        Map<String, Object> row = findRow(context, id);
        if (row == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "记录不存在：" + id);
        }
        return DynamicRowSupport.normalizeRow(context.schema(), row);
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

        String status = input.containsKey("status")
            ? DynamicValueSupport.parseStatus(input.get("status")) : CommonStatus.ACTIVE;
        Map<String, Object> values = new LinkedHashMap<>();
        DynamicValueSupport.collectWritableValues(schema, input, values);

        if (schema.hasColumn("institution_id")) {
            DynamicValueSupport.putInstitutionValue(schema, values, institutionId);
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
        DynamicValueSupport.applyStatusAudit(values, status, now, userId);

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
        DynamicValueSupport.collectWritableValues(schema, input, values);

        if (input.containsKey("status")) {
            String newStatus = DynamicValueSupport.parseStatus(input.get("status"));
            String currentStatus = existing.get("status") == null ? "" : String.valueOf(existing.get("status"));
            if (!newStatus.equals(currentStatus)) {
                values.put("status", newStatus);
                DynamicValueSupport.applyStatusAudit(values, newStatus, now, userId);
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
        int updated = jdbcTemplate.update("UPDATE " + DynamicQuerySupport.quote(context.table().getPhysicalTable())
                + " SET `deleted` = 1, `deleted_at` = ?, `deleted_by` = ?, `updated_at` = ?, `updated_by` = ?"
                + " WHERE `id` = ? AND `deleted` = 0" + scopeClause(context),
            now, userId, now, userId, id);
        if (updated == 0) {
            throw new BusinessException(ResultCode.NOT_FOUND, "记录不存在：" + id);
        }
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
        String placeholders = parsed.stream().map(item -> "?").collect(Collectors.joining(", "));
        String table = DynamicQuerySupport.quote(context.table().getPhysicalTable());
        String scope = scopeClause(context);
        // 先按同一数据范围核对选中记录：有记录不在范围内时整批拒绝，不做部分删除
        Long matched = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM " + table + " WHERE `id` IN (" + placeholders
                + ") AND `deleted` = 0" + scope,
            Long.class, parsed.toArray());
        if (matched == null || matched != parsed.size()) {
            throw new BusinessException(ResultCode.NOT_FOUND, "部分记录不存在或不在数据范围内，已取消删除");
        }
        Long userId = currentUserId();
        LocalDateTime now = LocalDateTime.now();
        List<Object> args = new ArrayList<>();
        args.add(now);
        args.add(userId);
        args.add(now);
        args.add(userId);
        args.addAll(parsed);
        return jdbcTemplate.update("UPDATE " + table
                + " SET `deleted` = 1, `deleted_at` = ?, `deleted_by` = ?, `updated_at` = ?, `updated_by` = ?"
                + " WHERE `id` IN (" + placeholders + ") AND `deleted` = 0" + scope,
            args.toArray());
    }

    @Override
    @Transactional
    public Map<String, Object> updateStatus(String tableCode, Long id, String status) {
        TableContext context = requireTable(tableCode);
        String normalized = DynamicValueSupport.parseStatus(status);
        if (findRow(context, id) == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "记录不存在：" + id);
        }
        Long userId = currentUserId();
        LocalDateTime now = LocalDateTime.now();
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("status", normalized);
        DynamicValueSupport.applyStatusAudit(values, normalized, now, userId);
        values.put("updated_at", now);
        values.put("updated_by", userId);
        updateRow(context, id, values);
        return getById(tableCode, id);
    }

    // ------------------------------------------------------------------ 基础操作

    private TableContext requireTable(String tableCode) {
        String code = DynamicQuerySupport.trimToNull(tableCode);
        if (code == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "表编码不能为空");
        }
        DynamicTableEntity table = dynamicTableMapper.selectOne(
            new LambdaQueryWrapper<DynamicTableEntity>()
                .eq(DynamicTableEntity::getTableCode, code));
        if (table == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "动态表不存在：" + code);
        }
        if (!CommonStatus.ACTIVE.equals(table.getStatus())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "动态表已停用：" + code);
        }
        // 只读视图登记不是动态数据接口的对象：读写都拦（视图带 JOIN 时写入要么报错要么
        // 部分列可穿透），给出正确通道指引，别让客户误用窄通道
        if (DynamicTableEntity.KIND_VIEW_READONLY.equals(table.getTableKind())) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "「" + table.getTableName() + "」登记的是只读视图，动态数据接口不提供视图读写："
                    + "请在列表配置中把 query_table 指向 " + table.getPhysicalTable()
                    + "，走通用列表接口 /system/lists/{资源编码}/page");
        }
        DynamicSchema schema = dynamicSchemaService.schema(table.getPhysicalTable());
        return new TableContext(table, schema);
    }

    private Map<String, Object> findRow(TableContext context, Long id) {
        if (id == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "记录ID不能为空");
        }
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
            "SELECT " + DynamicQuerySupport.selectList(context.schema())
                + " FROM " + DynamicQuerySupport.quote(context.table().getPhysicalTable())
                + " WHERE `id` = ? AND `deleted` = 0" + scopeClause(context), id);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private void insert(TableContext context, Map<String, Object> values) {
        String columns = values.keySet().stream().map(DynamicQuerySupport::quote)
            .collect(Collectors.joining(", "));
        String placeholders = values.keySet().stream().map(key -> "?").collect(Collectors.joining(", "));
        jdbcTemplate.update("INSERT INTO " + DynamicQuerySupport.quote(context.table().getPhysicalTable())
                + " (" + columns + ") VALUES (" + placeholders + ")",
            values.values().toArray());
    }

    private void updateRow(TableContext context, Long id, Map<String, Object> values) {
        String setClause = values.keySet().stream()
            .map(key -> DynamicQuerySupport.quote(key) + " = ?")
            .collect(Collectors.joining(", "));
        List<Object> args = new ArrayList<>(values.values());
        args.add(id);
        int updated = jdbcTemplate.update("UPDATE " + DynamicQuerySupport.quote(context.table().getPhysicalTable())
                + " SET " + setClause + " WHERE `id` = ? AND `deleted` = 0" + scopeClause(context),
            args.toArray());
        if (updated == 0) {
            throw new BusinessException(ResultCode.NOT_FOUND, "记录不存在：" + id);
        }
    }

    /**
     * 按页面配置的数据范围收窄查询条件；未配置资源的动态表保持原有行为。
     *
     * <p>资源键固定为物理表名；已配置但维度执行器缺失、行内容不合法时
     * {@link DataScopeApplier#conditions} 直接抛错，不静默放行。</p>
     */
    private List<String> scopeConditions(TableContext context) {
        if (dataScopeResourceRegistry == null || dataScopeApplier == null) {
            return List.of();
        }
        String resourceKey = context.table().getPhysicalTable();
        if (dataScopeResourceRegistry.find(resourceKey).isEmpty()) {
            return List.of();
        }
        return dataScopeApplier.quotedConditions(resourceKey);
    }

    private QueryParts scopedWhere(TableContext context, QueryParts base) {
        List<String> conditions = scopeConditions(context);
        if (conditions.isEmpty()) {
            return base;
        }
        return new QueryParts(base.sql() + " AND " + String.join(" AND ", conditions), base.args());
    }

    private String scopeClause(TableContext context) {
        List<String> conditions = scopeConditions(context);
        if (conditions.isEmpty()) {
            return "";
        }
        return " AND " + String.join(" AND ", conditions);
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
        String value = DynamicQuerySupport.trimToNull(raw);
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

    private record TableContext(DynamicTableEntity table, DynamicSchema schema) {
    }
}
