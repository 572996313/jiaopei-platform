package com.cornerstone.core.system;

import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.system.domain.entity.SystemConfigEntity;
import com.cornerstone.core.system.mapper.SystemConfigMapper;
import com.cornerstone.core.system.service.impl.SystemConfigServiceImpl;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 系统参数批量删除：逐条复用单删守卫，重复 id 只删一次，遇到内置/不存在的记录立即中止。
 *
 * <p>整批回滚依赖 {@code @Transactional}，单元测试拿不到真实事务，这里只锁定循环与守卫
 * 的行为边界；事务语义由集成环境验证。</p>
 */
@ExtendWith(MockitoExtension.class)
class SystemConfigServiceImplTest {

    @Mock
    private SystemConfigMapper systemConfigMapper;

    private SystemConfigServiceImpl service() {
        return new SystemConfigServiceImpl(systemConfigMapper);
    }

    private SystemConfigEntity config(Long id, boolean system) {
        SystemConfigEntity entity = new SystemConfigEntity();
        entity.setId(id);
        entity.setConfigKey("demo.key." + id);
        entity.setIsSystem(system);
        return entity;
    }

    @Test
    void deleteBatchDeduplicatesAndDeletesEachId() {
        when(systemConfigMapper.selectById(11L)).thenReturn(config(11L, false));
        when(systemConfigMapper.selectById(12L)).thenReturn(config(12L, false));

        service().deleteBatch(List.of(11L, 12L, 11L));

        // 重复 id 不应重复删除
        verify(systemConfigMapper, times(1)).physicalDeleteById(11L);
        verify(systemConfigMapper, times(1)).physicalDeleteById(12L);
    }

    @Test
    void deleteBatchStopsAtSystemConfig() {
        when(systemConfigMapper.selectById(11L)).thenReturn(config(11L, false));
        when(systemConfigMapper.selectById(12L)).thenReturn(config(12L, true));

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service().deleteBatch(List.of(11L, 12L)));

        assertEquals(ResultCode.BAD_REQUEST, exception.getResultCode());
        assertTrue(exception.getMessage().contains("系统内置"), exception.getMessage());
        // 前一条已进入删除，失败由事务回滚兜底；内置那条不能被删
        verify(systemConfigMapper).physicalDeleteById(11L);
        verify(systemConfigMapper, never()).physicalDeleteById(12L);
    }

    @Test
    void deleteBatchRejectsMissingConfig() {
        when(systemConfigMapper.selectById(13L)).thenReturn(null);

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service().deleteBatch(List.of(13L)));

        assertEquals(ResultCode.NOT_FOUND, exception.getResultCode());
        verify(systemConfigMapper, never()).physicalDeleteById(13L);
    }
}
