package com.cornerstone.core.common.web;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 当前 HTTP 请求参数的静态读取工具（基于 {@link RequestContextHolder}）。
 *
 * <p>供需要「原始请求参数」的通用组件使用，例如通用列表查询把全量查询参数原样透传给
 * 业务 hook，而不在底座 DTO 里逐个声明业务参数名。同名参数只取第一个值；
 * 无请求上下文（纯单测、异步线程）时返回空 map，不抛异常。</p>
 */
public final class RequestParamSupport {

    private RequestParamSupport() {
    }

    /** 当前请求的全量参数（同名参数取第一个值）；无请求上下文返回空 map。 */
    public static Map<String, String> currentParams() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (!(attributes instanceof ServletRequestAttributes servlet) || servlet.getRequest() == null) {
            return Map.of();
        }
        Map<String, String> params = new LinkedHashMap<>();
        servlet.getRequest().getParameterMap().forEach((name, values) -> {
            if (name != null && values != null && values.length > 0 && values[0] != null) {
                params.put(name, values[0]);
            }
        });
        return params;
    }

    /** 取当前请求的单个参数（同名参数取第一个值）；不存在或无请求上下文返回 null。 */
    public static String currentParam(String name) {
        if (name == null) {
            return null;
        }
        return currentParams().get(name);
    }
}
