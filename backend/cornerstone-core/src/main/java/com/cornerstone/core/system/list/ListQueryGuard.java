package com.cornerstone.core.system.list;

/**
 * 通用列表查询前置校验 hook：处理单表配置表达不了的固定语义
 * （如按登录机构收窄、没有可访问范围时直接返回空）。
 *
 * <p>实现类按 {@link #key()} 注册，配置里通过 {@code query_meta_json.preGuard} 引用；
 * 同一 key 重复注册会在启动期失败。业务模块需要的额外请求参数从
 * {@link ListQueryContext#param(String)} 读取。</p>
 */
public interface ListQueryGuard {

    /** 配置里引用的稳定 hook 键，如某个业务列表的固定范围校验。 */
    String key();

    /**
     * 在固定过滤之后、客户端 conditions 之前应用。
     *
     * @return false 表示本次查询结果必为空（调用方不再查库）；true 表示继续查询
     */
    boolean apply(ListQueryContext context);
}
