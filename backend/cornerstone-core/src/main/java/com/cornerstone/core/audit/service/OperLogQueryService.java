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
 */
@Service
public class OperLogQueryService {

    private static final QueryDefinition<OperLogEntity> QUERY =
        QueryDefinition.of(OperLogEntity.class);

    private final OperLogMapper operLogMapper;

    public OperLogQueryService(OperLogMapper operLogMapper) {
        this.operLogMapper = operLogMapper;
    }

    /** 分页查询操作日志,默认按操作时间倒序。 */
    public PageResult<OperLogView> page(OperLogPageQuery query) {
        QueryWrapper<OperLogEntity> wrapper = QUERY.newWrapper();
        QUERY.apply(wrapper, query);

        Page<OperLogEntity> page = operLogMapper.selectPage(
            new Page<>(query.getPage(), query.getPageSize()), wrapper);
        return PageResult.of(page, page.getRecords().stream().map(this::toView).toList(),
            aggregates(query));
    }

    /**
     * 按当前筛选条件统计全部记录(与页码无关)。客户端未请求聚合时返回 null,
     * 响应里省略该字段,存量接口的响应形状不变。
     *
     * <p>统计 SQL 与分页查询共用同一套 WHERE(机构/校区守卫已在 Service 层之前,
     * 本服务只有 conditions),但不带排序与分页。没有时间筛选时也照算——日志表量级
     * 由运维通过定期清理控制,不做隐式跳过,避免"有时有合计、有时没有"。</p>
     */
    private Map<String, Object> aggregates(OperLogPageQuery query) {
        List<QueryDefinition.AggregateSpec> specs = QUERY.parseAggregates(query.getAggregates());
        if (specs.isEmpty()) {
            return null;
        }
        QueryWrapper<OperLogEntity> wrapper = QUERY.newWrapper();
        // 只重放筛选条件,不带排序:聚合查询没有 ORDER BY 的必要,也不该受翻页影响
        QueryConditionSupport.apply(wrapper, query.getConditions(), QUERY.conditionSpecs());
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
