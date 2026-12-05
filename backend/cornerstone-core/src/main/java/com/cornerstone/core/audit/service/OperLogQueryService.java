package com.cornerstone.core.audit.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cornerstone.core.audit.domain.OperLogEntity;
import com.cornerstone.core.audit.dto.OperLogPageQuery;
import com.cornerstone.core.audit.dto.OperLogView;
import com.cornerstone.core.audit.mapper.OperLogMapper;
import com.cornerstone.core.common.api.PageResult;
import com.cornerstone.core.common.model.QueryDefinition;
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
        return PageResult.of(page, page.getRecords().stream().map(this::toView).toList());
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
