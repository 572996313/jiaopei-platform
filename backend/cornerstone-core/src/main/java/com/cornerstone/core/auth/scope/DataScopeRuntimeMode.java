package com.cornerstone.core.auth.scope;

/**
 * 数据范围拦截器的全局运行模式（部署期开关，cornerstone.data-scope.mode）。
 *
 * <p>上线顺序：{@link #OFF}（不介入）→ {@link #SHADOW}（只计算并记录，不改 SQL）→
 * {@link #ENFORCE}（按 {@code @DataScope(mode = AUTO)} 改写 SQL）。</p>
 */
public enum DataScopeRuntimeMode {

    /** 不启用拦截器，现有显式守卫照旧。 */
    OFF,

    /** 影子模式：只记录将追加的条件，不改写 SQL。 */
    SHADOW,

    /** 执行模式：AUTO 接口按资源声明自动改写 SQL。 */
    ENFORCE
}
