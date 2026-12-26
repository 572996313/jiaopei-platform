package com.cornerstone.core.system.list;

import com.cornerstone.core.common.model.QueryDefinition;
import com.cornerstone.core.system.dto.ListConfigView;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import java.util.Map;

/**
 * 通用列表查询前置校验 hook 的上下文。
 *
 * <p>只暴露配置与请求参数，不暴露 Mapper：hook 需要查库时自行注入对应业务 Mapper，
 * 保持底座不感知业务表。hook 往 {@link #wrapper()} 追加的条件与固定过滤同级，
 * 先于客户端 conditions 与排序生效。</p>
 *
 * <p>请求参数以中性的 {@code params} map 透传（控制器收全量查询参数），底座不预置
 * 业务模块的参数名；hook 需要业务参数时按名字自行读取（{@link #param(String)}）。</p>
 */
public final class ListQueryContext {

    private final String resourceCode;
    private final ListConfigView config;
    private final QueryDefinition<Object> definition;
    private final QueryWrapper<Object> wrapper;
    private final Map<String, String> params;
    private final String keyword;

    public ListQueryContext(String resourceCode,
                            ListConfigView config,
                            QueryDefinition<Object> definition,
                            QueryWrapper<Object> wrapper,
                            Map<String, String> params,
                            String keyword) {
        this.resourceCode = resourceCode;
        this.config = config;
        this.definition = definition;
        this.wrapper = wrapper;
        this.params = params == null ? Map.of() : Map.copyOf(params);
        this.keyword = keyword;
    }

    public String resourceCode() {
        return resourceCode;
    }

    public ListConfigView config() {
        return config;
    }

    public QueryDefinition<Object> definition() {
        return definition;
    }

    public QueryWrapper<Object> wrapper() {
        return wrapper;
    }

    public String keyword() {
        return keyword;
    }

    /** 取通用列表请求参数；底座只内置 institutionId / status，其余参数由业务 hook 自行约定。 */
    public String param(String name) {
        if (name == null) {
            return null;
        }
        return params.get(name);
    }
}
