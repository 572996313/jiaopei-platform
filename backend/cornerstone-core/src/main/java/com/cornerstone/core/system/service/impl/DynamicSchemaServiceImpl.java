package com.cornerstone.core.system.service.impl;

import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.config.MybatisPlusConfig;
import com.cornerstone.core.system.dto.DynamicColumnView;
import com.cornerstone.core.system.dto.DynamicSchema;
import com.cornerstone.core.system.dto.DynamicTableAvailableView;
import com.cornerstone.core.system.service.DynamicSchemaService;
import com.cornerstone.core.system.service.support.DynamicRowSupport;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.regex.Pattern;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * 动态表结构读取：库结构读 INFORMATION_SCHEMA，与底座的 SchemaDictionaryService 同一口径。
 *
 * <p>两条硬约束：</p>
 * <ol>
 *   <li><b>只读、不建表</b>：物理表由管理员先建好，本类只认 INFORMATION_SCHEMA 的事实；</li>
 *   <li><b>列名白名单</b>：通用接口拼 SQL 的列名只能来自这里解析出的真实列，
 *       请求参数里的任意字符串永远不会直接进 SQL。</li>
 * </ol>
 */
@Service
public class DynamicSchemaServiceImpl implements DynamicSchemaService {

    /** 表结构不会每秒变；60 秒足够让新加的列可见，又不至于每次请求都扫元数据。 */
    private static final long CACHE_TTL_MILLIS = 60_000L;

    /** 物理表名与列名都必须是普通标识符，杜绝反引号/空白/注释符混进 SQL。 */
    private static final Pattern IDENTIFIER = Pattern.compile("^[A-Za-z0-9_]+$");

    /** 通用单表接口要求每张登记的物理表都带这 13 个系统列。 */
    private static final Set<String> REQUIRED_COLUMNS = Set.of(
        "id", "status",
        "created_at", "created_by", "updated_at", "updated_by",
        "enabled_at", "enabled_by", "disabled_at", "disabled_by",
        "deleted", "deleted_at", "deleted_by");

    /** 系统托管列：值由接口维护，新增/编辑 payload 不接受直接写入。 */
    private static final Set<String> RESERVED_COLUMNS = REQUIRED_COLUMNS;

    /** 事件时间列只在状态变化时写入，因此物理表必须允许为空。 */
    private static final Set<String> NULLABLE_EVENT_COLUMNS = Set.of(
        "enabled_at", "enabled_by", "disabled_at", "disabled_by", "deleted_at", "deleted_by");

    /** 这些列不做筛选条件：删除列恒为 0，操作人列对页面没有筛选价值。 */
    private static final Set<String> FILTER_EXCLUDED_COLUMNS = Set.of(
        "deleted", "created_by", "updated_by", "enabled_by", "disabled_by");

    private static final String COLUMNS_SQL = """
        SELECT COLUMN_NAME, DATA_TYPE, COLUMN_TYPE, IS_NULLABLE, COLUMN_DEFAULT,
               COLUMN_COMMENT, COLUMN_KEY, EXTRA, CHARACTER_MAXIMUM_LENGTH,
               NUMERIC_PRECISION, NUMERIC_SCALE
        FROM INFORMATION_SCHEMA.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ?
        ORDER BY ORDINAL_POSITION
        """;

    private static final String TABLES_SQL = """
        SELECT TABLE_NAME, TABLE_TYPE, TABLE_COMMENT
        FROM INFORMATION_SCHEMA.TABLES
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_TYPE IN ('BASE TABLE', 'VIEW')
          AND TABLE_NAME NOT LIKE 'flyway\\_%'
        ORDER BY TABLE_NAME
        """;

    private final JdbcTemplate jdbcTemplate;
    private final ConcurrentMap<String, CacheEntry> cache = new ConcurrentHashMap<>();

    @Autowired
    public DynamicSchemaServiceImpl(
        @Qualifier(MybatisPlusConfig.PRIMARY_DS) DataSource primaryDataSource) {
        this(new JdbcTemplate(primaryDataSource));
    }

    /** 单测用：直接注入 JdbcTemplate，便于构造各种 INFORMATION_SCHEMA 返回。 */
    DynamicSchemaServiceImpl(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public DynamicSchema schema(String physicalTable) {
        String table = requireIdentifier(physicalTable, "物理表名");
        CacheEntry cached = cache.get(table);
        long now = System.currentTimeMillis();
        if (cached != null && now - cached.loadedAt() < CACHE_TTL_MILLIS) {
            return cached.schema();
        }
        synchronized (this) {
            cached = cache.get(table);
            if (cached != null && System.currentTimeMillis() - cached.loadedAt() < CACHE_TTL_MILLIS) {
                return cached.schema();
            }
            DynamicSchema fresh = load(table);
            cache.put(table, new CacheEntry(fresh, System.currentTimeMillis()));
            return fresh;
        }
    }

    @Override
    public List<DynamicColumnView> columns(String physicalTable) {
        String table = requireIdentifier(physicalTable, "物理表名");
        List<DynamicColumnView> columns = jdbcTemplate.query(
            COLUMNS_SQL, (rs, rowNum) -> toColumn(rs), table);
        if (columns == null || columns.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "物理表不存在或没有任何字段：" + table);
        }
        for (DynamicColumnView column : columns) {
            if (!IDENTIFIER.matcher(column.columnName()).matches()) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "物理表列名只能包含字母、数字和下划线：" + column.columnName());
            }
        }
        return List.copyOf(columns);
    }

    @Override
    public List<DynamicColumnView> viewColumns(String physicalTable) {
        String view = requireIdentifier(physicalTable, "视图名");
        List<DynamicColumnView> columns = jdbcTemplate.query(
            COLUMNS_SQL, (rs, rowNum) -> toColumn(rs), view);
        if (columns == null || columns.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "视图不存在或没有任何字段：" + view);
        }
        boolean hasId = false;
        for (DynamicColumnView column : columns) {
            if (!IDENTIFIER.matcher(column.columnName()).matches()) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "视图列名只能包含字母、数字和下划线：" + column.columnName());
            }
            if ("id".equalsIgnoreCase(column.columnName())) {
                hasId = true;
            }
        }
        // 通用列表翻页的稳定键铁律：视图没有主键，必须显式带出 id 列兜底
        if (!hasId) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "视图缺少稳定键列 id：" + view + "。只读视图必须带出 id 列，"
                    + "COUNT + LIMIT 翻页没有稳定键会重复/丢行");
        }
        return List.copyOf(columns);
    }

    @Override
    public List<DynamicTableAvailableView> listTables(Set<String> registeredPhysicalTables) {
        Set<String> registered = new LinkedHashSet<>();
        if (registeredPhysicalTables != null) {
            for (String name : registeredPhysicalTables) {
                if (name != null) {
                    registered.add(name.toLowerCase(Locale.ROOT));
                }
            }
        }
        return jdbcTemplate.query(TABLES_SQL, (rs, rowNum) -> {
            String tableName = rs.getString("TABLE_NAME");
            return new DynamicTableAvailableView(
                tableName,
                nullToEmpty(rs.getString("TABLE_COMMENT")),
                registered.contains(tableName.toLowerCase(Locale.ROOT)),
                "VIEW".equalsIgnoreCase(rs.getString("TABLE_TYPE")));
        });
    }

    @Override
    public void evict(String physicalTable) {
        if (physicalTable != null && !physicalTable.isBlank()) {
            cache.remove(physicalTable.trim());
        }
    }

    private DynamicSchema load(String physicalTable) {
        List<DynamicColumnView> columns = jdbcTemplate.query(
            COLUMNS_SQL, (rs, rowNum) -> toColumn(rs), physicalTable);
        validateStructure(physicalTable, columns);
        return new DynamicSchema(physicalTable, List.copyOf(columns));
    }

    /**
     * 校验登记的物理表是否符合通用单表接口的约定。
     * 抽成静态方法，既给 load 用，也方便单测覆盖各种缺列/非空场景。
     */
    static void validateStructure(String physicalTable, List<DynamicColumnView> columns) {
        if (columns == null || columns.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "物理表不存在或没有任何字段：" + physicalTable);
        }

        Set<String> present = new LinkedHashSet<>();
        for (DynamicColumnView column : columns) {
            if (!IDENTIFIER.matcher(column.columnName()).matches()) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "物理表列名只能包含字母、数字和下划线：" + column.columnName());
            }
            present.add(column.columnName().toLowerCase(Locale.ROOT));
        }
        List<String> missing = REQUIRED_COLUMNS.stream()
            .filter(required -> !present.contains(required))
            .sorted()
            .toList();
        if (!missing.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "物理表缺少必备列：" + String.join("、", missing)
                    + "。动态表必须带 id、status、审计列、启停时间列和逻辑删除列");
        }

        DynamicColumnView idColumn = columns.stream()
            .filter(column -> "id".equalsIgnoreCase(column.columnName()))
            .findFirst()
            .orElseThrow();
        if (!idColumn.primaryKey()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "物理表的 id 列必须是主键");
        }

        for (DynamicColumnView column : columns) {
            String name = column.columnName().toLowerCase(Locale.ROOT);
            if (NULLABLE_EVENT_COLUMNS.contains(name) && !column.nullable()) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "物理表列 " + column.columnName() + " 必须允许为空：该列只在对应状态变化时才写入");
            }
        }
    }

    private DynamicColumnView toColumn(java.sql.ResultSet rs) throws java.sql.SQLException {
        String columnName = rs.getString("COLUMN_NAME");
        String dataType = dataTypeOf(rs.getString("DATA_TYPE"), rs.getString("COLUMN_TYPE"));
        String lower = columnName.toLowerCase(Locale.ROOT);
        boolean reserved = RESERVED_COLUMNS.contains(lower);
        boolean supported = !"unsupported".equals(dataType);
        boolean nullable = "YES".equalsIgnoreCase(rs.getString("IS_NULLABLE"));
        String comment = rs.getString("COLUMN_COMMENT");
        String extra = nullToEmpty(rs.getString("EXTRA"));

        long maxLengthValue = rs.getLong("CHARACTER_MAXIMUM_LENGTH");
        Long maxLength = rs.wasNull() ? null : maxLengthValue;
        int precisionValue = rs.getInt("NUMERIC_PRECISION");
        Integer numericPrecision = rs.wasNull() ? null : precisionValue;
        int scaleValue = rs.getInt("NUMERIC_SCALE");
        Integer numericScale = rs.wasNull() ? null : scaleValue;

        return new DynamicColumnView(
            columnName,
            toCamel(columnName),
            comment == null || comment.isBlank() ? columnName : comment,
            dataType,
            nullToEmpty(rs.getString("COLUMN_TYPE")),
            nullable,
            "PRI".equalsIgnoreCase(rs.getString("COLUMN_KEY")),
            extra.toLowerCase(Locale.ROOT).contains("auto_increment"),
            rs.getString("COLUMN_DEFAULT") != null,
            maxLength,
            numericPrecision,
            numericScale,
            reserved,
            supported,
            supported && !reserved && "text".equals(dataType),
            supported,
            supported && !FILTER_EXCLUDED_COLUMNS.contains(lower),
            supported && !reserved);
    }

    /** MySQL 类型归一化为接口类型；blob/geometry 等标为 unsupported，不参与读写。 */
    static String dataTypeOf(String dataType, String columnType) {
        String type = dataType == null ? "" : dataType.toLowerCase(Locale.ROOT);
        String raw = columnType == null ? "" : columnType.toLowerCase(Locale.ROOT);
        return switch (type) {
            case "tinyint" -> raw.startsWith("tinyint(1)") ? "boolean" : "number";
            case "smallint", "mediumint", "int", "integer", "bigint",
                 "decimal", "numeric", "float", "double", "real", "bit" -> "number";
            case "date" -> "date";
            case "datetime", "timestamp" -> "datetime";
            case "json" -> "text";
            case "varchar", "char", "tinytext", "text", "mediumtext", "longtext",
                 "enum", "set", "time" -> "text";
            default -> "unsupported";
        };
    }

    /**
     * 下划线转驼峰：created_at → createdAt。
     *
     * <p>列名转驼峰既用于表结构的 prop，也用于接口返回行的键，实现放在
     * {@link DynamicRowSupport}，这里只做委托，避免两处各写一份。</p>
     */
    public static String toCamel(String name) {
        return DynamicRowSupport.toCamel(name);
    }

    private static String requireIdentifier(String value, String label) {
        if (value == null || value.isBlank()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, label + "不能为空");
        }
        String trimmed = value.trim();
        if (!IDENTIFIER.matcher(trimmed).matches()) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                label + "只能包含字母、数字和下划线：" + trimmed);
        }
        return trimmed;
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private record CacheEntry(DynamicSchema schema, long loadedAt) {
    }
}
