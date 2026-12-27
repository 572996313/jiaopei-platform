package com.cornerstone.core.common.security;

import com.cornerstone.core.system.dto.ListConfigView;
import com.cornerstone.core.system.list.GenericListService;
import com.cornerstone.core.system.service.ListConfigService;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.ByteArrayHttpMessageConverter;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/**
 * 旧版列表接口的敏感字段展示收口。
 *
 * <p>通用列表通过 {@code /system/lists/{resourceCode}/...} 取数时已自行挂上列表配置的
 * {@code columns_json[].sensitiveDisplay}；仍走旧接口（如 {@code /system/users/page}、
 * {@code /education/teachers/page}）的列表页则优先按前端列表带上的资源编码请求头
 * （同 endpoint 多资源时可区分），否则按请求路径反查启用的列表配置，
 * 在响应序列化前把同一份展示覆盖挂到 {@link SensitiveDisplayContext}，
 * 这样实体与列表 DTO 上的 {@link SensitiveField} 都会按「列表配置 → 字段默认」统一输出脱敏/明文。</p>
 *
 * <p>只处理 GET 且只按精确 endpoint 匹配，详情、创建、更新等非列表接口不会命中，
 * 仍按字段注解默认展示，避免编辑回填拿到掩码值。</p>
 */
@ControllerAdvice(annotations = RestController.class)
public class SensitiveLegacyResponseAdvice implements ResponseBodyAdvice<Object> {

    private final ObjectProvider<ListConfigService> listConfigServiceProvider;
    private final ObjectMapper objectMapper;

    public SensitiveLegacyResponseAdvice(ObjectProvider<ListConfigService> listConfigServiceProvider,
                                         ObjectMapper objectMapper) {
        this.listConfigServiceProvider = listConfigServiceProvider;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        return !ByteArrayHttpMessageConverter.class.isAssignableFrom(converterType)
            && !StringHttpMessageConverter.class.isAssignableFrom(converterType)
            && (returnType.hasMethodAnnotation(ResponseBody.class)
                || returnType.getContainingClass().isAnnotationPresent(RestController.class));
    }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType selectedContentType,
                                  Class<? extends HttpMessageConverter<?>> selectedConverterType,
                                  ServerHttpRequest request, ServerHttpResponse response) {
        if (body == null || body instanceof byte[] || body instanceof org.springframework.core.io.Resource) {
            return body;
        }
        // 只有列表取数是 GET；创建/更新/删除响应沿用字段默认展示，避免把编辑回填值脱敏
        if (!"GET".equalsIgnoreCase(request.getMethod().name())) {
            return body;
        }
        if (SensitiveDisplayContext.isResourceResolved()) {
            return body;
        }
        // WebMvc 切片测试等最小上下文没有列表配置服务，直接跳过
        ListConfigService listConfigService = listConfigServiceProvider.getIfAvailable();
        if (listConfigService == null) {
            return body;
        }
        String path = request.getURI().getPath();
        ListConfigView config = resolveConfig(listConfigService, request, path);
        SensitiveDisplayContext.markResourceResolved(config == null ? null : config.resourceCode());
        if (config == null) {
            return body;
        }
        Map<String, SensitiveField.Display> overrides =
            GenericListService.parseSensitiveDisplayOverrides(config.columnsJson(), objectMapper);
        if (!overrides.isEmpty()) {
            SensitiveDisplayContext.setOverrides(overrides);
        }
        return body;
    }

    /**
     * 找到当前请求对应的列表配置：优先用前端列表带上的资源编码请求头
     * （同一 endpoint 可被多个列表资源共用，如后台账号与小程序账号），
     * 并校验其 endpoint 与当前请求路径一致；否则按路径反查。
     */
    private ListConfigView resolveConfig(ListConfigService listConfigService,
                                         ServerHttpRequest request, String path) {
        String normalizedPath = normalizePath(path);
        if (normalizedPath == null) {
            return null;
        }
        String header = request.getHeaders().getFirst("X-List-Resource-Code");
        if (header != null && !header.isBlank()) {
            ListConfigView candidate = listConfigService.getByResourceCode(header.trim());
            if (candidate != null && normalizedPath.equals(normalizePath(candidate.endpoint()))) {
                return candidate;
            }
        }
        String resourceCode = listConfigService.findResourceCodeByEndpoint(normalizedPath);
        return resourceCode == null ? null : listConfigService.getByResourceCode(resourceCode);
    }

    /** 去掉 /api 前缀与查询串，统一成 /xxx 形式用于 endpoint 比对。 */
    private static String normalizePath(String path) {
        if (path == null || path.isBlank()) {
            return null;
        }
        String normalized = path;
        int query = normalized.indexOf('?');
        if (query >= 0) {
            normalized = normalized.substring(0, query);
        }
        if (normalized.startsWith("/api/")) {
            normalized = normalized.substring(4);
        }
        return normalized.startsWith("/") ? normalized : "/" + normalized;
    }
}
