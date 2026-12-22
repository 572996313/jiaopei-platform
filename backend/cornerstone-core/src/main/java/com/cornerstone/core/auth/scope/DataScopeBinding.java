package com.cornerstone.core.auth.scope;

import java.util.regex.Pattern;

/**
 * 一张表上某个数据范围维度对应的列与收窄方式。
 *
 * <p>列名只来自服务端资源声明，不接受客户端输入；这里额外做一次字符校验，
 * 防止以后把声明搬到数据库配置时拼出意外的 SQL。</p>
 *
 * @param dimensionKey 维度标识，如 {@code CAMPUS} / {@code ORG}
 * @param column       列名，可带表别名（如 {@code c.id}）
 * @param mode         收窄方式
 * @param sentinelValue 哨兵值，仅 {@link DataScopeColumnMode#WITH_ALL_SENTINEL} 使用
 */
public record DataScopeBinding(
    String dimensionKey,
    String column,
    DataScopeColumnMode mode,
    long sentinelValue
) {

    private static final Pattern COLUMN_PATTERN =
        Pattern.compile("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)?");

    public DataScopeBinding {
        if (dimensionKey == null || dimensionKey.isBlank()) {
            throw new IllegalArgumentException("数据范围维度不能为空");
        }
        if (column == null || !COLUMN_PATTERN.matcher(column).matches()) {
            throw new IllegalArgumentException("数据范围列名不合法：" + column);
        }
        if (mode == null) {
            mode = DataScopeColumnMode.DIRECT;
        }
        if (mode != DataScopeColumnMode.WITH_ALL_SENTINEL && sentinelValue != 0L) {
            throw new IllegalArgumentException("只有哨兵列模式才能声明哨兵值：" + column);
        }
    }

    /** 非哨兵列使用：不需要额外指定哨兵值。 */
    public DataScopeBinding(String dimensionKey, String column, DataScopeColumnMode mode) {
        this(dimensionKey, column, mode, 0L);
    }
}
