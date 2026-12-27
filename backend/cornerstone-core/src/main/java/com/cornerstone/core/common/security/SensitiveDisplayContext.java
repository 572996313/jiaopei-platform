package com.cornerstone.core.common.security;

import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 单次请求内敏感字段展示方式覆盖（来自列表配置 columns_json[].sensitiveDisplay）。
 *
 * <p>覆盖值挂在当前 HttpServletRequest 属性上，随请求结束自动消失，不进入线程上下文，
 * 因此不会污染异步任务或后续请求，也不会被 Redis 等非 Web ObjectMapper 读取。</p>
 *
 * <p>普通（非通用）列表接口会在响应阶段按当前请求路径反查对应列表配置，把
 * {@code sensitiveDisplay} 挂到本上下文，供旧版响应脱敏切面复用同一套配置口径。</p>
 */
public final class SensitiveDisplayContext {

    private static final String ATTRIBUTE = "cornerstone.sensitive.display.overrides";
    private static final String MAP_ATTRIBUTE = "cornerstone.sensitive.display.map";
    private static final String RESOURCE_ATTRIBUTE = "cornerstone.sensitive.display.resource";
    /** 反查列表配置时已尝试过的路径，避免每个响应都重复查库/查缓存 */
    private static final String RESOLVED_ATTRIBUTE = "cornerstone.sensitive.display.resolved";

    private SensitiveDisplayContext() {
    }

    public static void setOverrides(Map<String, SensitiveField.Display> overrides) {
        HttpServletRequest request = currentRequest();
        if (request == null) {
            return;
        }
        if (overrides == null || overrides.isEmpty()) {
            request.removeAttribute(ATTRIBUTE);
            request.removeAttribute(MAP_ATTRIBUTE);
        } else {
            Map<SensitiveField.Display, Set<String>> frozen = new LinkedHashMap<>();
            groupByDisplay(overrides).forEach((display, properties) -> frozen.put(display, Set.copyOf(properties)));
            request.setAttribute(ATTRIBUTE, Map.copyOf(new LinkedHashMap<>(overrides)));
            request.setAttribute(MAP_ATTRIBUTE, Map.copyOf(frozen));
        }
    }

    /** 按展示方式分组属性名，供全局敏感脱敏切面按列覆盖。 */
    public static Map<SensitiveField.Display, Set<String>> groupByDisplay(
            Map<String, SensitiveField.Display> overrides) {
        Map<SensitiveField.Display, Set<String>> grouped = new LinkedHashMap<>();
        if (overrides != null) {
            overrides.forEach((property, display) ->
                grouped.computeIfAbsent(display, key -> new LinkedHashSet<>()).add(property));
        }
        return grouped;
    }

    /** 当前请求内按展示方式分组的敏感属性。 */
    @SuppressWarnings("unchecked")
    public static Map<SensitiveField.Display, Set<String>> overrideMap() {
        HttpServletRequest request = currentRequest();
        if (request == null) {
            return Map.of();
        }
        Object raw = request.getAttribute(MAP_ATTRIBUTE);
        return raw instanceof Map<?, ?> map ? (Map<SensitiveField.Display, Set<String>>) map : Map.of();
    }

    @SuppressWarnings("unchecked")
    public static SensitiveField.Display override(String property) {
        HttpServletRequest request = currentRequest();
        if (request == null || property == null) {
            return null;
        }
        Object raw = request.getAttribute(ATTRIBUTE);
        if (raw instanceof Map<?, ?> map && map.get(property) instanceof SensitiveField.Display display) {
            return display;
        }
        return null;
    }

    /** 记录本次请求已反查到的列表资源编码；null 表示不是列表接口。 */
    public static void markResourceResolved(String resourceCode) {
        HttpServletRequest request = currentRequest();
        if (request == null) {
            return;
        }
        request.setAttribute(RESOLVED_ATTRIBUTE, Boolean.TRUE);
        if (resourceCode != null) {
            request.setAttribute(RESOURCE_ATTRIBUTE, resourceCode);
        }
    }

    /** 当前请求是否已尝试过按路径反查列表配置。 */
    public static boolean isResourceResolved() {
        HttpServletRequest request = currentRequest();
        return request != null && Boolean.TRUE.equals(request.getAttribute(RESOLVED_ATTRIBUTE));
    }

    public static String resolvedResource() {
        HttpServletRequest request = currentRequest();
        return request == null ? null : (String) request.getAttribute(RESOURCE_ATTRIBUTE);
    }

    private static HttpServletRequest currentRequest() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes instanceof ServletRequestAttributes servletAttributes) {
            return servletAttributes.getRequest();
        }
        return null;
    }
}
