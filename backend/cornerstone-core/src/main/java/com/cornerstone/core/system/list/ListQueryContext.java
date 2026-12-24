package com.cornerstone.core.system.list;

import com.cornerstone.core.common.model.QueryDefinition;
import com.cornerstone.core.system.dto.ListConfigView;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;

/**
 * 通用列表查询前置校验 hook 的上下文。
 *
 * <p>只暴露配置与请求参数，不暴露 Mapper：hook 需要查库时自行注入对应业务 Mapper，
 * 保持底座不感知业务表。hook 往 {@link #wrapper()} 追加的条件与固定过滤同级，
 * 先于客户端 conditions 与排序生效。</p>
 */
public final class ListQueryContext {

    private final String resourceCode;
    private final ListConfigView config;
    private final QueryDefinition<Object> definition;
    private final QueryWrapper<Object> wrapper;
    private final String institutionId;
    private final String campusId;
    private final String status;
    private final String keyword;

    public ListQueryContext(String resourceCode,
                            ListConfigView config,
                            QueryDefinition<Object> definition,
                            QueryWrapper<Object> wrapper,
                            String institutionId,
                            String campusId,
                            String status,
                            String keyword) {
        this.resourceCode = resourceCode;
        this.config = config;
        this.definition = definition;
        this.wrapper = wrapper;
        this.institutionId = institutionId;
        this.campusId = campusId;
        this.status = status;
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

    /** 取通用列表请求参数；只支持 institutionId / campusId / status。 */
    public String param(String name) {
        return switch (name) {
            case "institutionId" -> institutionId;
            case "campusId" -> campusId;
            case "status" -> status;
            default -> null;
        };
    }
}
