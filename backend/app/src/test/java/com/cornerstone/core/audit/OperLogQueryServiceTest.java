package com.cornerstone.core.audit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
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
import com.cornerstone.core.system.service.SystemConfigService;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * 操作日志查询:聚合统计按当前筛选条件统计全部记录,与分页数据互不影响;
 * 无时间条件时默认限定查询窗口(分区裁剪),显式给了 createdAt 条件则不兜底。
 */
class OperLogQueryServiceTest {

    private final OperLogMapper operLogMapper = mock(OperLogMapper.class);
    private final SystemConfigService systemConfigService = mock(SystemConfigService.class);
    private final OperLogQueryService service = new OperLogQueryService(operLogMapper, systemConfigService);

    @Test
    void 未请求聚合时不发聚合SQL且响应无聚合字段() {
        when(operLogMapper.selectPage(any(), any())).thenReturn(pageOf(new OperLogEntity()));
        when(systemConfigService.getIntConfig(anyString(), anyInt())).thenReturn(0);

        PageResult<OperLogView> result = service.page(new OperLogPageQuery());

        assertNull(result.aggregates());
        verify(operLogMapper, never()).selectMaps(any());
    }

    @Test
    void 聚合按筛选条件统计全部记录并按请求字段回填() {
        when(operLogMapper.selectPage(any(), any())).thenReturn(pageOf(new OperLogEntity()));
        when(operLogMapper.selectMaps(any())).thenReturn(List.of(Map.of("agg_0", 123.5, "agg_1", 456L)));
        when(systemConfigService.getIntConfig(anyString(), anyInt())).thenReturn(0);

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
        when(systemConfigService.getIntConfig(anyString(), anyInt())).thenReturn(0);

        OperLogPageQuery query = new OperLogPageQuery();
        query.setAggregates("[{\"field\":\"durationMs\",\"op\":\"avg\"}]");

        PageResult<OperLogView> result = service.page(query);

        assertNull(result.aggregates().get("durationMs"));
    }

    @Test
    void 无时间条件时兜底默认查询窗口() {
        when(operLogMapper.selectPage(any(), any())).thenReturn(pageOf(new OperLogEntity()));
        when(systemConfigService.getIntConfig(eq(OperLogQueryService.QUERY_WINDOW_MONTHS_KEY), anyInt()))
            .thenReturn(6);

        service.page(new OperLogPageQuery());

        ArgumentCaptor<QueryWrapper<OperLogEntity>> captor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(operLogMapper).selectPage(any(), captor.capture());
        assertTrue(captor.getValue().getSqlSegment().contains("created_at >="),
            captor.getValue().getSqlSegment());
    }

    @Test
    void 显式给出时间条件时不追加默认窗口() {
        when(operLogMapper.selectPage(any(), any())).thenReturn(pageOf(new OperLogEntity()));
        when(systemConfigService.getIntConfig(eq(OperLogQueryService.QUERY_WINDOW_MONTHS_KEY), anyInt()))
            .thenReturn(6);

        OperLogPageQuery query = new OperLogPageQuery();
        query.setConditions("[{\"field\":\"createdAt\",\"op\":\"gte\",\"value\":\"2025-01-01 00:00:00\"}]");
        service.page(query);

        ArgumentCaptor<QueryWrapper<OperLogEntity>> captor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(operLogMapper).selectPage(any(), captor.capture());
        // 只有客户端那条 gte,没有第二条 created_at >= 兜底(ORDER BY 里的 created_at 不算)
        assertEquals(1,
            captor.getValue().getSqlSegment().split("created_at >=", -1).length - 1,
            captor.getValue().getSqlSegment());
    }

    @Test
    void 窗口配0时不兜底() {
        when(operLogMapper.selectPage(any(), any())).thenReturn(pageOf(new OperLogEntity()));
        when(systemConfigService.getIntConfig(eq(OperLogQueryService.QUERY_WINDOW_MONTHS_KEY), anyInt()))
            .thenReturn(0);

        service.page(new OperLogPageQuery());

        ArgumentCaptor<QueryWrapper<OperLogEntity>> captor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(operLogMapper).selectPage(any(), captor.capture());
        assertTrue(!captor.getValue().getSqlSegment().contains("created_at >="),
            captor.getValue().getSqlSegment());
    }

    private static Page<OperLogEntity> pageOf(OperLogEntity entity) {
        Page<OperLogEntity> page = new Page<>(1, 10);
        page.setRecords(List.of(entity));
        page.setTotal(1);
        return page;
    }
}
