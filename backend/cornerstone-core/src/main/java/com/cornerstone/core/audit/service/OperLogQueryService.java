package com.cornerstone.core.audit.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cornerstone.core.audit.domain.OperLogEntity;
import com.cornerstone.core.audit.dto.OperLogPageQuery;
import com.cornerstone.core.audit.dto.OperLogView;
import com.cornerstone.core.audit.mapper.OperLogMapper;
import com.cornerstone.core.common.api.PageResult;
import com.cornerstone.core.common.model.QueryConditionSupport;
import com.cornerstone.core.common.model.QueryDefinition;
import com.cornerstone.core.system.service.SystemConfigService;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * 操作日志查询服务(只读,日志只增不改)。
 *
 * <p>可查询/可排序字段全部来自 {@link OperLogEntity} 上的 {@code @QueryField} 注解，
 * 本类不再维护排序/条件白名单与手写 if 链，也不再声明默认序——实体继承的
 * {@code createdAt} 由 {@link QueryDefinition} 自动按创建时间倒序兜底。</p>
 *
 * <p>时间窗口兜底：oper_log 已按月分区（audit-migration V4/V102），不带时间条件的
 * 查询与聚合会扫全部分区并随历史线性变慢。客户端未给 createdAt 条件时默认限定
 * 最近 N 个月（系统参数 {@code audit.partition.query_window_months}，0 = 不限定），
 * 显式给了 createdAt 条件则以客户端为准。</p>
 */
@Service
public class OperLogQueryService {

    /** 系统参数键：无时间条件时的默认查询窗口（月，0=不限定） */
    public static final String QUERY_WINDOW_MONTHS_KEY = "audit.partition.query_window_months";

    private static final QueryDefinition<OperLogEntity> QUERY =
        QueryDefinition.of(OperLogEntity.class);

    private final OperLogMapper operLogMapper;
    private final SystemConfigService systemConfigService;

    public OperLogQueryService(OperLogMapper operLogMapper, SystemConfigService systemConfigService) {
        this.operLogMapper = operLogMapper;
        this.systemConfigService = systemConfigService;
    }

    /** 分页查询操作日志,默认按操作时间倒序。 */
    public PageResult<OperLogView> page(OperLogPageQuery query) {
        QueryWrapper<OperLogEntity> wrapper = QUERY.newWrapper();
        QUERY.apply(wrapper, query);
        applyDefaultTimeWindow(wrapper, query.getConditions());

        Page<OperLogEntity> page = operLogMapper.selectPage(
            query.toPage(), wrapper);
        return PageResult.of(page, page.getRecords().stream().map(this::toView).toList(),
            aggregates(query));
    }

    /**
     * 按当前筛选条件统计全部记录(与页码无关)。客户端未请求聚合时返回 null,
     * 响应里省略该字段,存量接口的响应形状不变。
     *
     * <p>统计 SQL 与分页查询共用同一套 WHERE(机构/校区守卫已在 Service 层之前,
     * 本服务只有 conditions),但不带排序与分页;时间窗口兜底与分页查询同口径,
     * 避免"合计是全史的、列表是近 N 月的"两边口径打架。</p>
     */
    private Map<String, Object> aggregates(OperLogPageQuery query) {
        List<QueryDefinition.AggregateSpec> specs = QUERY.parseAggregates(query.getAggregates());
        if (specs.isEmpty()) {
            return null;
        }
        QueryWrapper<OperLogEntity> wrapper = QUERY.newWrapper();
        // 只重放筛选条件,不带排序:聚合查询没有 ORDER BY 的必要,也不该受翻页影响
        QueryConditionSupport.apply(wrapper, query.getConditions(), QUERY.conditionSpecs());
        applyDefaultTimeWindow(wrapper, query.getConditions());
        QUERY.applyAggregates(wrapper, specs);

        List<Map<String, Object>> rows = operLogMapper.selectMaps(wrapper);
        Map<String, Object> result = new LinkedHashMap<>();
        Map<String, Object> row = rows.isEmpty() ? Map.of() : rows.get(0);
        for (QueryDefinition.AggregateSpec spec : specs) {
            // 键用客户端请求的字段名,值取服务端生成的别名列;SUM/AVG 无匹配行时为 null
            result.put(spec.field(), row.get(spec.alias()));
        }
        return result;
    }

    /**
     * 无 createdAt 条件时按系统参数追加默认时间窗口(分页与聚合共用)。
     * 客户端显式给了 createdAt 条件则完全不动——服务端不悄悄改查询语义。
     */
    private void applyDefaultTimeWindow(QueryWrapper<OperLogEntity> wrapper, String conditionsJson) {
        int windowMonths = systemConfigService.getIntConfig(QUERY_WINDOW_MONTHS_KEY, 6);
        if (windowMonths <= 0 || hasCreatedAtCondition(conditionsJson)) {
            return;
        }
        LocalDateTime floor = YearMonth.now().minusMonths(windowMonths - 1).atDay(1).atStartOfDay();
        wrapper.ge("created_at", floor);
    }

    /** conditions 里是否已有 createdAt 条件(不区分大小写/空格;客户端绕过白名单的字段会被 QueryConditionSupport 拒掉,这里只做启发式判断) */
    private boolean hasCreatedAtCondition(String conditionsJson) {
        if (conditionsJson == null || conditionsJson.isBlank()) {
            return false;
        }
        String compact = conditionsJson.toLowerCase().replaceAll("\\s", "");
        return compact.contains("\"field\":\"createdat\"");
    }

    private OperLogView toView(OperLogEntity entity) {
        return new OperLogView(
            entity.getId(),
            entity.getTraceId(),
            entity.getUserId(),
            entity.getUsername(),
            entity.getOrgId(),
            entity.getPortal(),
            entity.getLoginProvider(),
            entity.getOperation(),
            entity.getActionType(),
            entity.getMethod(),
            entity.getPath(),
            entity.getClientIp(),
            entity.getUserAgent(),
            entity.getParams(),
            entity.getErrorMsg(),
            entity.getSuccess(),
            entity.getDurationMs(),
            entity.getCreatedAt()
        );
    }
}
