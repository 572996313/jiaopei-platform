package com.cornerstone.core.common.security;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.config.MybatisPlusConfig;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 敏感字段存量数据回填：启动时把仍是明文的加密字段改为确定性密文（{@code enc:v2:}），
 * 并为带搜索令牌伴生列的字段补齐 HMAC 子串令牌。
 *
 * <p>幂等：只处理 {@code <> 'enc:v2:%'} 的值或令牌为空的加密行；已经是 v2 且令牌齐全的行跳过。
 * 放在全部单例初始化完成后执行（{@link SmartInitializingSingleton}），确保 Bean 装配完成、
 * Flyway 结构迁移已先执行；异常按表记录并继续其它表，避免单表脏数据阻断整个应用启动。</p>
 */
@Slf4j
@Component
public class SensitiveBackfillRunner implements SmartInitializingSingleton {

    private final JdbcTemplate jdbcTemplate;
    private final List<EntityBinding> bindings;

    public SensitiveBackfillRunner(@Qualifier(MybatisPlusConfig.PRIMARY_DS) DataSource primaryDataSource) {
        this.jdbcTemplate = new JdbcTemplate(primaryDataSource);
        this.bindings = scanBindings();
    }

    @Override
    public void afterSingletonsInstantiated() {
        long total = 0;
        for (EntityBinding binding : bindings) {
            try {
                total += backfill(binding);
            } catch (Exception exception) {
                log.warn("敏感字段存量回填跳过表 {}: {}", binding.table(), exception.getMessage());
            }
        }
        if (total > 0) {
            log.info("敏感字段存量回填完成：加密/补令牌 {} 行", total);
        }
    }

    private long backfill(EntityBinding binding) {
        String selectSql = "SELECT `id`, `" + binding.column() + "`"
            + (binding.tokenColumn() != null ? ", `" + binding.tokenColumn() + "`" : "")
            + " FROM `" + binding.table() + "` WHERE `" + binding.column() + "` IS NOT NULL"
            + " AND `" + binding.column() + "` <> '' AND (`" + binding.column()
            + "` NOT LIKE 'enc:v2:%'"
            + (binding.tokenColumn() != null ? " OR `" + binding.tokenColumn() + "` IS NULL" : "")
            + ")";
        SensitiveCipher cipher = SensitiveCipher.current();
        List<Object[]> updates = new ArrayList<>();
        jdbcTemplate.query(selectSql, rs -> {
            String raw = rs.getString(2);
            if (raw == null || raw.isEmpty()) {
                return;
            }
            boolean needsToken = binding.tokenColumn() != null
                && (rs.getString(3) == null || rs.getString(3).isEmpty());
            boolean deterministic = raw.startsWith(SensitiveCipher.PREFIX_V2);
            if (deterministic && !needsToken) {
                return;
            }
            // 存量可能是明文，也可能是旧的随机 IV 密文（v1）；统一先解出明文再转确定性密文
            String plain = cipher.isEncrypted(raw) ? cipher.decrypt(raw) : raw;
            String encrypted = deterministic ? raw : cipher.encryptDeterministic(plain);
            if (binding.tokenColumn() != null) {
                updates.add(new Object[] {encrypted, cipher.searchTokensJson(plain), rs.getLong(1)});
            } else {
                updates.add(new Object[] {encrypted, rs.getLong(1)});
            }
        });
        if (updates.isEmpty()) {
            return 0;
        }
        String updateSql = binding.tokenColumn() != null
            ? "UPDATE `" + binding.table() + "` SET `" + binding.column() + "` = ?, `"
                + binding.tokenColumn() + "` = ? WHERE `id` = ?"
            : "UPDATE `" + binding.table() + "` SET `" + binding.column() + "` = ? WHERE `id` = ?";
        jdbcTemplate.batchUpdate(updateSql, updates);
        return updates.size();
    }

    private List<EntityBinding> scanBindings() {
        ClassPathScanningCandidateComponentProvider scanner =
            new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(TableName.class));
        List<EntityBinding> result = new ArrayList<>();
        for (var candidate : scanner.findCandidateComponents("com.cornerstone")) {
            Class<?> entityClass;
            try {
                entityClass = Class.forName(candidate.getBeanClassName(), false,
                    Thread.currentThread().getContextClassLoader());
            } catch (Throwable ignored) {
                continue;
            }
            TableName tableName = entityClass.getAnnotation(TableName.class);
            if (tableName == null || tableName.value().isBlank()) {
                continue;
            }
            String idColumn = resolveIdColumn(entityClass);
            for (Class<?> current = entityClass; current != null && current != Object.class;
                 current = current.getSuperclass()) {
                for (Field field : current.getDeclaredFields()) {
                    SensitiveField sensitive = field.getAnnotation(SensitiveField.class);
                    if (sensitive == null
                        || sensitive.storage() != SensitiveField.Storage.ENCRYPT) {
                        continue;
                    }
                    String column = resolveColumn(field);
                    String tokenColumn = null;
                    if (sensitive.fuzzySearch()) {
                        Field tokenField = findField(entityClass, field.getName() + "Search");
                        if (tokenField == null) {
                            log.warn("实体 {} 字段 {} 缺少搜索令牌伴生属性，跳过令牌回填",
                                entityClass.getSimpleName(), field.getName());
                        } else {
                            tokenColumn = resolveColumn(tokenField);
                        }
                    }
                    result.add(new EntityBinding(tableName.value(), idColumn, column, tokenColumn));
                }
            }
        }
        return List.copyOf(result);
    }

    private static Field findField(Class<?> type, String name) {
        for (Class<?> current = type; current != null && current != Object.class;
             current = current.getSuperclass()) {
            try {
                return current.getDeclaredField(name);
            } catch (NoSuchFieldException ignored) {
                // 继续向上查找
            }
        }
        return null;
    }

    private static String resolveIdColumn(Class<?> entityClass) {
        for (Class<?> current = entityClass; current != null && current != Object.class;
             current = current.getSuperclass()) {
            for (Field field : current.getDeclaredFields()) {
                TableId tableId = field.getAnnotation(TableId.class);
                if (tableId != null) {
                    return tableId.value().isBlank() ? camelToUnderline(field.getName()) : tableId.value();
                }
            }
        }
        return "id";
    }

    private static String resolveColumn(Field field) {
        TableField tableField = field.getAnnotation(TableField.class);
        if (tableField != null && tableField.value() != null && !tableField.value().isBlank()) {
            return tableField.value();
        }
        return camelToUnderline(field.getName());
    }

    private static String camelToUnderline(String name) {
        StringBuilder builder = new StringBuilder(name.length() + 4);
        for (int index = 0; index < name.length(); index++) {
            char current = name.charAt(index);
            if (Character.isUpperCase(current)) {
                builder.append('_').append(Character.toLowerCase(current));
            } else {
                builder.append(current);
            }
        }
        return builder.toString();
    }

    private record EntityBinding(String table, String idColumn, String column, String tokenColumn) {
    }
}
