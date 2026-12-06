package com.cornerstone.core.tenant.service.support;

import com.cornerstone.core.config.MybatisPlusConfig;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * 删除组织节点前的通用引用统计。
 *
 * <p>{@code TableReferenceService} 只覆盖挂了外键的表，而库里有若干业务表用
 * {@code institution_id} 关联组织却没有任何外键约束（计费、消息、文件、角色授权等），
 * 只查外键会漏掉它们。这里直接按列名扫元数据：所有带 {@code institution_id} 列的基础表
 * 都算引用方，当前库里这些表都有 {@code deleted} 列。</p>
 *
 * <p>计数口径：活数据一律挡删除；挂了外键的表连墓碑也要挡，因为逻辑删除的行仍占着外键，
 * 父行物理删除会被 1451 拒。没有外键的表只挡活数据，墓碑不挡——那里没有清理入口，
 * 挡了就成了死路。</p>
 *
 * <p>表名全部来自 INFORMATION_SCHEMA，不接受任何外部输入；仍做一次字符校验，避免元数据
 * 异常时把表名拼进 SQL。</p>
 */
@Service
public class InstitutionReferenceCounter {

    /** 元数据不会在运行中频繁变化，60 秒缓存足够避开每次删除都扫 INFORMATION_SCHEMA。 */
    private static final long CACHE_TTL_MILLIS = 60_000L;

    private static final Pattern TABLE_NAME_PATTERN = Pattern.compile("^[A-Za-z0-9_]+$");

    private static final String TABLES_SQL = """
        SELECT t.TABLE_NAME,
               t.TABLE_COMMENT,
               EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS c2
                      WHERE c2.TABLE_SCHEMA = t.TABLE_SCHEMA
                        AND c2.TABLE_NAME = t.TABLE_NAME
                        AND c2.COLUMN_NAME = 'deleted') AS has_deleted,
               EXISTS(SELECT 1 FROM INFORMATION_SCHEMA.KEY_COLUMN_USAGE k
                      WHERE k.TABLE_SCHEMA = t.TABLE_SCHEMA
                        AND k.TABLE_NAME = t.TABLE_NAME
                        AND k.COLUMN_NAME = 'institution_id'
                        AND k.REFERENCED_TABLE_NAME = 'sys_institution') AS has_fk
        FROM INFORMATION_SCHEMA.TABLES t
        JOIN INFORMATION_SCHEMA.COLUMNS c
          ON c.TABLE_SCHEMA = t.TABLE_SCHEMA
         AND c.TABLE_NAME = t.TABLE_NAME
        WHERE t.TABLE_SCHEMA = DATABASE()
          AND t.TABLE_TYPE = 'BASE TABLE'
          AND t.TABLE_NAME NOT LIKE 'flyway\\_%'
          AND t.TABLE_NAME <> 'sys_institution'
          AND c.COLUMN_NAME = 'institution_id'
        ORDER BY t.TABLE_NAME
        """;

    private final JdbcTemplate jdbcTemplate;

    private volatile List<InstitutionReferenceTable> cache;
    private volatile long cacheAt;

    public InstitutionReferenceCounter(
        @Qualifier(MybatisPlusConfig.PRIMARY_DS) DataSource primaryDataSource) {
        this.jdbcTemplate = new JdbcTemplate(primaryDataSource);
    }

    /**
     * 统计指定组织在各表中的引用，只返回会挡住删除的表。
     *
     * @param institutionId 组织 id
     * @return 阻挡删除的引用，按表名排序；为空表示可以删除
     */
    public List<InstitutionReferenceBlocker> blockers(Long institutionId) {
        List<InstitutionReferenceBlocker> blockers = new ArrayList<>();
        for (InstitutionReferenceTable table : tables()) {
            long[] counts = count(table, institutionId);
            long liveCount = counts[0];
            long tombstoneCount = counts[1];
            if (liveCount > 0 || (table.hasFk() && tombstoneCount > 0)) {
                blockers.add(new InstitutionReferenceBlocker(
                    table.tableName(), table.tableComment(), liveCount, tombstoneCount, table.hasFk()));
            }
        }
        return blockers;
    }

    /** 一次查询同时取活数据与墓碑条数：[0] 活数据，[1] 已逻辑删除。 */
    private long[] count(InstitutionReferenceTable table, Long institutionId) {
        String tableName = table.tableName();
        if (tableName == null || !TABLE_NAME_PATTERN.matcher(tableName).matches()) {
            throw new IllegalStateException("非法的表名：" + tableName);
        }
        // 用 CASE 而不是 SUM(deleted = 0)：即便某张表的 deleted 允许为 NULL，也不会被静默漏计
        String sql = table.hasDeleted()
            ? "SELECT COALESCE(SUM(CASE WHEN deleted = 0 THEN 1 ELSE 0 END), 0),"
                + " COALESCE(SUM(CASE WHEN deleted = 1 THEN 1 ELSE 0 END), 0)"
                + " FROM `" + tableName + "` WHERE institution_id = ?"
            : "SELECT COUNT(*), 0 FROM `" + tableName + "` WHERE institution_id = ?";
        return jdbcTemplate.queryForObject(sql, (resultSet, rowNum) ->
            new long[] {resultSet.getLong(1), resultSet.getLong(2)}, institutionId);
    }

    private List<InstitutionReferenceTable> tables() {
        List<InstitutionReferenceTable> snapshot = cache;
        if (snapshot != null && System.currentTimeMillis() - cacheAt < CACHE_TTL_MILLIS) {
            return snapshot;
        }
        synchronized (this) {
            if (cache != null && System.currentTimeMillis() - cacheAt < CACHE_TTL_MILLIS) {
                return cache;
            }
            List<InstitutionReferenceTable> loaded = jdbcTemplate.query(TABLES_SQL,
                (resultSet, rowNum) -> new InstitutionReferenceTable(
                    resultSet.getString("TABLE_NAME"),
                    resultSet.getString("TABLE_COMMENT"),
                    resultSet.getBoolean("has_deleted"),
                    resultSet.getBoolean("has_fk")));
            cache = List.copyOf(loaded);
            cacheAt = System.currentTimeMillis();
            return cache;
        }
    }

    /** 一张带 institution_id 列的引用表。 */
    private record InstitutionReferenceTable(String tableName, String tableComment,
                                             boolean hasDeleted, boolean hasFk) {
    }

    /**
     * 一处会挡住组织删除的引用。
     *
     * @param tableName      引用方表名
     * @param tableComment   表注释，报错时展示给用户
     * @param liveCount      未删除的引用行数
     * @param tombstoneCount 已逻辑删除的引用行数（仅挂了外键的表需要清理）
     * @param fkTable        该表是否挂了指向 sys_institution 的外键
     */
    public record InstitutionReferenceBlocker(String tableName, String tableComment,
                                              long liveCount, long tombstoneCount,
                                              boolean fkTable) {

        /** 报错展示名：优先用表注释，没有注释时退回表名。 */
        public String label() {
            return tableComment == null || tableComment.isBlank() ? tableName : tableComment;
        }
    }
}
