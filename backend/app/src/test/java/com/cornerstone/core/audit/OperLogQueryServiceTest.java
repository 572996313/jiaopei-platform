package com.cornerstone.core.audit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cornerstone.core.audit.domain.OperLogEntity;
import com.cornerstone.core.audit.dto.OperLogPageQuery;
import com.cornerstone.core.audit.dto.OperLogView;
import com.cornerstone.core.audit.mapper.OperLogMapper;
import com.cornerstone.core.audit.service.OperLogQueryService;
import com.cornerstone.core.common.api.PageResult;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * 操作日志查询:聚合统计按当前筛选条件统计全部记录,与分页数据互不影响。
 */
class OperLogQueryServiceTest {

    private final OperLogMapper operLogMapper = mock(OperLogMapper.class);
    private final OperLogQueryService service = new OperLogQueryService(operLogMapper);

    @Test
    void 未请求聚合时不发聚合SQL且响应无聚合字段() {
        when(operLogMapper.selectPage(any(), any())).thenReturn(pageOf(new OperLogEntity()));

        PageResult<OperLogView> result = service.page(new OperLogPageQuery());

        assertNull(result.aggregates());
        verify(operLogMapper, never()).selectMaps(any());
    }

    @Test
    void 聚合按筛选条件统计全部记录并按请求字段回填() {
        when(operLogMapper.selectPage(any(), any())).thenReturn(pageOf(new OperLogEntity()));
        when(operLogMapper.selectMaps(any())).thenReturn(List.of(Map.of("agg_0", 123.5, "agg_1", 456L)));

        OperLogPageQuery query = new OperLogPageQuery();
        query.setConditions("[{\"field\":\"success\",\"op\":\"eq\",\"value\":\"true\"}]");
        query.setAggregates("[{\"field\":\"durationMs\",\"op\":\"avg\"},{\"field\":\"id\",\"op\":\"sum\"}]");

        PageResult<OperLogView> result = service.page(query);

        assertEquals(123.5, result.aggregates().get("durationMs"));
        assertEquals(456L, result.aggregates().get("id"));

        // 聚合 SQL 必须带上与分页一致的筛选条件,否则合计会算成全表
        ArgumentCaptor<QueryWrapper<OperLogEntity>> captor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(operLogMapper).selectMaps(captor.capture());
        QueryWrapper<OperLogEntity> aggregateWrapper = captor.getValue();
        assertEquals("AVG(duration_ms) AS agg_0,SUM(id) AS agg_1", aggregateWrapper.getSqlSelect());
        assertTrue(aggregateWrapper.getSqlSegment().contains("success ="),
            aggregateWrapper.getSqlSegment());
        assertTrue(aggregateWrapper.getParamNameValuePairs().values().contains(Boolean.TRUE),
            aggregateWrapper.getParamNameValuePairs().toString());
    }

    @Test
    void 聚合结果为空时按字段返回null() {
        when(operLogMapper.selectPage(any(), any())).thenReturn(pageOf(new OperLogEntity()));
        when(operLogMapper.selectMaps(any())).thenReturn(List.of());

        OperLogPageQuery query = new OperLogPageQuery();
        query.setAggregates("[{\"field\":\"durationMs\",\"op\":\"avg\"}]");

        PageResult<OperLogView> result = service.page(query);

        assertNull(result.aggregates().get("durationMs"));
    }

    private static Page<OperLogEntity> pageOf(OperLogEntity entity) {
        Page<OperLogEntity> page = new Page<>(1, 10);
        page.setRecords(List.of(entity));
        page.setTotal(1);
        return page;
    }
}
