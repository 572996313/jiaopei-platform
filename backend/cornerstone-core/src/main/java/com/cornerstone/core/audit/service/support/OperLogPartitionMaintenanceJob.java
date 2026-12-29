package com.cornerstone.core.audit.service.support;

import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import com.cornerstone.core.system.service.SystemConfigService;

/**
 * 操作日志分区维护任务：提前建分区 + 可选保留期清理。
 *
 * <p>oper_log 按 {@code RANGE COLUMNS(created_at)} 按月分区（audit-migration V4/V102），
 * 分区即归档单元：保留期清理 = DROP PARTITION，秒级完成、不锁全表；未来要整体导出留档
 * 走 PARTITION EXCHANGE，不做逐行 DELETE。</p>
 *
 * <p>两件事都在本任务里，每天凌晨 3:40 跑一趟（与孤儿文件清理 3:30 错开）：</p>
 * <ul>
 *   <li><b>补分区</b>：把「当前月+2」到「下一年底」之间缺的月份逐个 REORGANIZE pmax 拆出。
 *       pmax 为空时该 DDL 代价极低，正常运行下水位早已建好、每天都是空跑。</li>
 *   <li><b>清过期</b>：系统参数 {@code audit.partition.retention_months} &gt; 0 时，删除早于
 *       「当前月 - 保留月数」的月分区（历史数据整体丢弃，属审计口径决策）。
 *       月内数据不删，保留月数是“至少保留”的下限；默认 0 = 永久保留。</li>
 *   <li><b>pbegin/pmax 永不清</b>：pbegin 收纳迁移前的早期历史、pmax 是空兜底，
 *       都不属于某个月的分区——清理只匹配 {@code pYYYYMM} 形态的分区名。</li>
 * </ul>
 *
 * <p>运行时开关走系统参数（AGENTS.md「系统参数优先入库」）：
 * {@code audit.partition.maintenance_enabled}（默认 true，配 false 停止维护）、
 * {@code audit.partition.retention_months}（默认 0 = 永久保留）。
 * 调度开关复用底座 {@code @EnableScheduling}（见 FileStorageConfiguration）。</p>
 *
 * <p>日志库不可达时只告警不重试——第二天还会再跑，留痕的分区维护没有及时性要求。</p>
 */
@Component
public class OperLogPartitionMaintenanceJob {

    private static final Logger log = LoggerFactory.getLogger(OperLogPartitionMaintenanceJob.class);

    /** 系统参数键：分区维护总开关（配 false 停止补分区与清理） */
    public static final String MAINTENANCE_ENABLED_KEY = "audit.partition.maintenance_enabled";

    /** 系统参数键：保留月数（0=永久保留；&gt;0 时早于「当前月-N」的月分区被 DROP） */
    public static final String RETENTION_MONTHS_KEY = "audit.partition.retention_months";

    /** 分区表名：日志库由 auditFlyway 管的基线表，各项目同名 */
    private static final String TABLE = "`oper_log`";

    /** 月分区名形态 pYYYYMM；pbegin/pmax 不匹配，天然豁免于清理 */
    private static final Pattern MONTHLY_PARTITION = Pattern.compile("^p(\\d{6})$");

    private static final DateTimeFormatter YYYYMM = DateTimeFormatter.ofPattern("uuuuMM");

    private final JdbcTemplate jdbcTemplate;
    private final SystemConfigService systemConfigService;

    @org.springframework.beans.factory.annotation.Autowired
    public OperLogPartitionMaintenanceJob(@Qualifier("auditDataSource") DataSource auditDataSource,
                                          SystemConfigService systemConfigService) {
        this(new JdbcTemplate(auditDataSource), systemConfigService);
    }

    /** 测试用:直接注入 JdbcTemplate,免 mock DataSource 连接 */
    OperLogPartitionMaintenanceJob(JdbcTemplate jdbcTemplate, SystemConfigService systemConfigService) {
        this.jdbcTemplate = jdbcTemplate;
        this.systemConfigService = systemConfigService;
    }

    /** 每天一次：先补分区（水位推进），再清过期（保留期开启时）。 */
    @Scheduled(cron = "0 40 3 * * ?")
    public void maintain() {
        if (!systemConfigService.getBooleanConfig(MAINTENANCE_ENABLED_KEY, true)) {
            return;
        }
        try {
            ensurePartitions();
            dropExpired();
        } catch (Exception e) {
            log.warn("操作日志分区维护失败(明天再试，不影响业务):{}", e.getMessage());
        }
    }

    /**
     * 把「当前月+2」到「下一年底」之间缺的月份逐个从 pmax 拆出（按时间升序，
     * 每次 REORGANIZE 只动 pmax）。已存在的月份直接跳过。
     */
    void ensurePartitions() {
        List<String> names = partitionNames();
        YearMonth floor = YearMonth.now().plusMonths(2);
        YearMonth ceil = YearMonth.now().plusYears(1).withMonth(12);
        for (YearMonth month = floor; !month.isAfter(ceil); month = month.plusMonths(1)) {
            String partition = "p" + month.format(YYYYMM);
            if (names.contains(partition)) {
                continue;
            }
            reorganizePmax(partition, month);
        }
    }

    /**
     * 保留期开启时，删除早于「当前月 - 保留月数」的月分区。
     * DROP PARTITION 对历史数据是整体丢弃，故默认关闭（0 = 永久保留）。
     */
    void dropExpired() {
        int retentionMonths = systemConfigService.getIntConfig(RETENTION_MONTHS_KEY, 0);
        if (retentionMonths <= 0) {
            return;
        }
        YearMonth keepFrom = YearMonth.now().minusMonths(retentionMonths);
        for (String name : partitionNames()) {
            Matcher matcher = MONTHLY_PARTITION.matcher(name);
            if (!matcher.matches()) {
                continue;
            }
            YearMonth month = YearMonth.parse(matcher.group(1), YYYYMM);
            if (month.isBefore(keepFrom)) {
                jdbcTemplate.execute("ALTER TABLE " + TABLE + " DROP PARTITION `" + name + "`");
                log.info("操作日志过期分区已清理 {}(保留期 {} 个月)", name, retentionMonths);
            }
        }
    }

    private List<String> partitionNames() {
        return jdbcTemplate.queryForList(
            "SELECT PARTITION_NAME FROM information_schema.PARTITIONS"
                + " WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'oper_log'"
                + " ORDER BY PARTITION_ORDINAL_POSITION",
            String.class);
    }

    /** 把 pmax 拆成「指定月份分区 + 新 pmax」，pmax 里的存量行按时间落位。 */
    private void reorganizePmax(String partition, YearMonth month) {
        String upperBound = month.plusMonths(1).atDay(1).toString();
        jdbcTemplate.execute("ALTER TABLE " + TABLE + " REORGANIZE PARTITION `pmax` INTO ("
            + "PARTITION `" + partition + "` VALUES LESS THAN ('" + upperBound + "'),"
            + "PARTITION `pmax` VALUES LESS THAN (MAXVALUE))");
        log.info("操作日志已补分区 {}(VALUES LESS THAN '{}')", partition, upperBound);
    }
}
