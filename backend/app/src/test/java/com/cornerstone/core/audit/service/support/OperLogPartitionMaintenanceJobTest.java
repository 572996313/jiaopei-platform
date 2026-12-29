package com.cornerstone.core.audit.service.support;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cornerstone.core.system.service.SystemConfigService;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 操作日志分区维护:补分区只动 pmax(REORGANIZE 拆出缺的月份)、
 * 清理只 DROP 月分区(pbegin/pmax 豁免)、保留期 0 时不动任何分区。
 */
class OperLogPartitionMaintenanceJobTest {

    private static final DateTimeFormatter YYYYMM = DateTimeFormatter.ofPattern("uuuuMM");

    private final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
    private final SystemConfigService systemConfigService = mock(SystemConfigService.class);
    private final OperLogPartitionMaintenanceJob job =
        new OperLogPartitionMaintenanceJob(jdbcTemplate, systemConfigService);

    private void withPartitions(String... names) {
        when(jdbcTemplate.queryForList(anyString(), eq(String.class)))
            .thenReturn(List.of(names));
    }

    private static String monthPartition(YearMonth month) {
        return "p" + month.format(YYYYMM);
    }

    @Test
    void 补分区只拆出缺的月份且逐个从pmax拆() {
        // 现状:基线建到 2028-12,当前月+2 落在已建区间时全是空跑
        YearMonth now = YearMonth.now();
        withPartitions("pbegin", monthPartition(now.plusMonths(2)),
            monthPartition(now.plusMonths(3)), "pmax");

        job.ensurePartitions();

        // 水位(下一年底)早已越过当前月+2~+3,缺的月份从当前月+4 起才有
        ArgumentCaptor<String> ddl = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate, org.mockito.Mockito.atLeastOnce())
            .execute(ddl.capture());
        assertTrue(ddl.getAllValues().stream()
            .allMatch(sql -> sql.contains("REORGANIZE PARTITION `pmax` INTO")
                && sql.contains("VALUES LESS THAN (MAXVALUE)")),
            "补分区只允许动 pmax:" + ddl.getAllValues());
    }

    @Test
    void 已存在的月份不重复建() {
        // 基线把 2026-11~2028-12 都建好了:若当前日期落在该区间,补分区应为零 DDL
        YearMonth now = YearMonth.now();
        if (now.isBefore(YearMonth.of(2028, 12))) {
            List<String> full = new java.util.ArrayList<>();
            full.add("pbegin");
            for (YearMonth m = YearMonth.of(2026, 11); !m.isAfter(YearMonth.of(2028, 12)); m = m.plusMonths(1)) {
                full.add(monthPartition(m));
            }
            full.add("pmax");
            withPartitions(full.toArray(String[]::new));

            job.ensurePartitions();

            verify(jdbcTemplate, never()).execute(anyString());
        }
    }

    @Test
    void 保留期0时不清任何分区() {
        when(systemConfigService.getIntConfig(OperLogPartitionMaintenanceJob.RETENTION_MONTHS_KEY, 0))
            .thenReturn(0);

        job.dropExpired();

        verify(jdbcTemplate, never()).execute(anyString());
    }

    @Test
    void 保留期开启时只DROP过期的月分区() {
        when(systemConfigService.getIntConfig(OperLogPartitionMaintenanceJob.RETENTION_MONTHS_KEY, 0))
            .thenReturn(12);
        // pbegin/pmax 豁免;未来月份不动
        withPartitions("pbegin", "p202501", "p202506", "p202601",
            monthPartition(YearMonth.now()), "pmax");

        job.dropExpired();

        ArgumentCaptor<String> ddl = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate, org.mockito.Mockito.times(2)).execute(ddl.capture());
        assertTrue(ddl.getAllValues().stream()
            .allMatch(sql -> sql.contains("DROP PARTITION `p2025")),
            "只清理过期月分区:" + ddl.getAllValues());
        // p202601 = 当前月往前推 12 个月的整月,属保留边界内,不应被清
        assertEquals(2, ddl.getAllValues().size());
    }
}
