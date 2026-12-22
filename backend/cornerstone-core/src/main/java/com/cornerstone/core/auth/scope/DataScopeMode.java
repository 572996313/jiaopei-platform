package com.cornerstone.core.auth.scope;

/**
 * 接口的数据范围执行模式（写在 {@code @DataScope} 上，随代码提交，不由前端传入）。
 *
 * <p>{@link #AUTO}：允许拦截器按资源声明自动追加条件；{@link #EXPLICIT}：方法内部显式调用
 * 统一入口或保留现有业务守卫，拦截器跳过该接口。</p>
 */
public enum DataScopeMode {

    /** 默认由拦截器按资源声明自动追加（灰度由全局运行模式控制）。 */
    AUTO,

    /** 显式处理：服务层自行调用统一入口或守卫，拦截器不再改写 SQL。 */
    EXPLICIT
}
