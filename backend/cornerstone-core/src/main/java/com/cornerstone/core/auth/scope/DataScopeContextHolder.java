package com.cornerstone.core.auth.scope;

/**
 * 请求级数据范围上下文（ThreadLocal）。
 *
 * <p>必须在请求结束时 {@link #clear()}，否则线程复用会污染后续请求；
 * 没有上下文（定时任务、内部调用、纯单测）时拦截器不介入。</p>
 */
public final class DataScopeContextHolder {

    private static final ThreadLocal<DataScopeRequestContext> HOLDER = new ThreadLocal<>();

    private DataScopeContextHolder() {
    }

    public static void set(DataScopeRequestContext context) {
        if (context == null) {
            HOLDER.remove();
            return;
        }
        HOLDER.set(context);
    }

    public static DataScopeRequestContext current() {
        return HOLDER.get();
    }

    public static void clear() {
        HOLDER.remove();
    }
}
