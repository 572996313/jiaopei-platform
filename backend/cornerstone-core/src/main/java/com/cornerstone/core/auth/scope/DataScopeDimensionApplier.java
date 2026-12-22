package com.cornerstone.core.auth.scope;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;

/**
 * 某个数据范围维度的条件追加器（底座 SPI）。
 *
 * <p>SQL 口径仍由各维度现有的守卫实现（如组织守卫、校区守卫）负责，
 * 这里只负责把资源声明里的「列 + 模式」翻译成对 wrapper 的调用；
 * 显式统一入口与后续 MyBatis 拦截器共用同一套实现，避免两处口径漂移。</p>
 */
public interface DataScopeDimensionApplier {

    /** 维度标识，与 {@link DataScopeBinding#dimensionKey()} 一致。 */
    String dimensionKey();

    /**
     * 把该维度的收窄条件追加到 wrapper。
     *
     * @param wrapper 字符串列 wrapper（列名来自服务端资源声明）
     * @param binding 资源上的维度绑定
     */
    <T> void apply(QueryWrapper<T> wrapper, DataScopeBinding binding);

    /**
     * 生成等价 SQL 条件片段，供 MyBatis 拦截器（AUTO / 影子模式）使用。
     *
     * @param qualifiedColumn 带表别名的列引用（如 {@code c.campus_id}）
     * @param binding         资源上的维度绑定
     * @return null 或空串表示不限制；受限时返回可交给 JSqlParser 解析的条件
     */
    default String toSqlCondition(String qualifiedColumn, DataScopeBinding binding) {
        throw new UnsupportedOperationException(
            "数据范围维度暂不支持生成 SQL 条件：" + dimensionKey());
    }
}
