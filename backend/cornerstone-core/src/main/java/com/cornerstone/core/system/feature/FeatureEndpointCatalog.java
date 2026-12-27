package com.cornerstone.core.system.feature;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.stereotype.Component;
import org.springframework.util.ClassUtils;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * 运行时接口目录：从 Spring MVC 的 {@link RequestMappingHandlerMapping} 读取真实处理器，
 * 供「页面功能」的接口选择器使用，也供启动引导器把旧权限码绑定到功能。
 *
 * <p>不解析源码、不靠 URL 通配：绑定键是控制器方法的全限定签名，接口换路径不影响授权。</p>
 */
@Component
public class FeatureEndpointCatalog {

    private static final Set<String> WRITE_METHODS = Set.of("POST", "PUT", "DELETE", "PATCH");
    private static final List<String> EXCLUDED_PREFIXES = List.of(
        "/api/auth", "/v3/api-docs", "/swagger", "/error", "/actuator", "/api/health"
    );

    private final RequestMappingHandlerMapping handlerMapping;

    public FeatureEndpointCatalog(RequestMappingHandlerMapping handlerMapping) {
        this.handlerMapping = handlerMapping;
    }

    /** 生成 HandlerMethod 的稳定键：类#方法(参数全限定名,...)。 */
    public static String handlerKey(HandlerMethod handlerMethod) {
        Class<?> controllerClass = ClassUtils.getUserClass(handlerMethod.getBeanType());
        String parameters = Arrays.stream(handlerMethod.getMethod().getParameterTypes())
            .map(Class::getName)
            .collect(Collectors.joining(","));
        return controllerClass.getName() + "#" + handlerMethod.getMethod().getName() + "(" + parameters + ")";
    }

    /** 全部业务接口，已排除认证、文档、健康检查与错误页。 */
    public List<FeatureEndpointDescriptor> list() {
        List<FeatureEndpointDescriptor> endpoints = new ArrayList<>();
        handlerMapping.getHandlerMethods().forEach((mapping, handlerMethod) -> {
            if (!(handlerMethod instanceof HandlerMethod method)) {
                return;
            }
            FeatureEndpointDescriptor descriptor = describe(mapping, method);
            if (descriptor != null) {
                endpoints.add(descriptor);
            }
        });
        endpoints.sort(Comparator
            .comparing(FeatureEndpointDescriptor::moduleLabel)
            .thenComparing(FeatureEndpointDescriptor::controllerName)
            .thenComparing(FeatureEndpointDescriptor::path)
            .thenComparing(FeatureEndpointDescriptor::httpMethod));
        return endpoints;
    }

    public Set<String> handlerKeys() {
        return list().stream()
            .map(FeatureEndpointDescriptor::handlerKey)
            .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /** 按 HTTP 方法与请求路径反查处理器键，供旧版列表资源查看明文时复用同一套接口授权口径。 */
    public Set<String> handlerKeysForPath(String httpMethod, String path) {
        if (httpMethod == null || path == null || path.isBlank()) {
            return Set.of();
        }
        String expectedMethod = httpMethod.trim().toUpperCase(java.util.Locale.ROOT);
        String expectedPath = path.trim();
        return list().stream()
            .filter(descriptor -> descriptor.httpMethod() != null
                && (descriptor.httpMethod().equals(expectedMethod)
                    || "ANY".equals(descriptor.httpMethod())
                    || descriptor.httpMethod().contains(expectedMethod)))
            .filter(descriptor -> descriptor.path() != null
                && Arrays.stream(descriptor.path().split("、"))
                    .map(String::trim)
                    .anyMatch(expectedPath::equals))
            .map(FeatureEndpointDescriptor::handlerKey)
            .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private FeatureEndpointDescriptor describe(RequestMappingInfo mapping, HandlerMethod handlerMethod) {
        Class<?> controllerClass = ClassUtils.getUserClass(handlerMethod.getBeanType());
        if (controllerClass.getName().startsWith("org.springframework.")) {
            return null;
        }
        // 通用列表接口按「列表资源」授权，不出现在普通接口选择器里，避免被当成普通 GET 绑定
        if (isListResourceEndpoint(handlerMethod)) {
            return null;
        }
        Set<String> paths = mapping.getPatternValues().stream()
            .filter(this::includePath)
            .collect(Collectors.toCollection(LinkedHashSet::new));
        if (paths.isEmpty()) {
            return null;
        }
        Set<String> httpMethods = mapping.getMethodsCondition().getMethods().stream()
            .map(RequestMethod::name)
            .collect(Collectors.toCollection(LinkedHashSet::new));
        String httpMethod = httpMethods.isEmpty() ? "ANY" : String.join(",", httpMethods);
        boolean write = httpMethods.stream().anyMatch(WRITE_METHODS::contains);
        Operation operation = AnnotatedElementUtils.findMergedAnnotation(
            handlerMethod.getMethod(), Operation.class);
        String summary = operation == null ? null : operation.summary();
        if (summary == null || summary.isBlank()) {
            summary = handlerMethod.getMethod().getName();
        }
        Tag tag = AnnotatedElementUtils.findMergedAnnotation(controllerClass, Tag.class);
        String controllerName = tag == null ? null : tag.name();
        if (controllerName == null || controllerName.isBlank()) {
            controllerName = controllerClass.getSimpleName().replace("Controller", "");
        }
        // 接口归属一律看 @FeatureApi（方法级优先，其次类级）
        List<String> featureKeys = new ArrayList<>();
        FeatureApi featureApi = AnnotatedElementUtils.findMergedAnnotation(
            handlerMethod.getMethod(), FeatureApi.class);
        if (featureApi == null) {
            featureApi = AnnotatedElementUtils.findMergedAnnotation(controllerClass, FeatureApi.class);
        }
        if (featureApi != null) {
            for (String key : featureApi.value()) {
                if (key != null && !key.isBlank()) {
                    featureKeys.add(key.trim());
                }
            }
        }
        return new FeatureEndpointDescriptor(
            handlerKey(handlerMethod),
            httpMethod,
            String.join("、", paths),
            summary,
            controllerName,
            controllerClass.getName(),
            moduleLabel(controllerClass.getName()),
            write,
            List.copyOf(featureKeys)
        );
    }

    private boolean includePath(String path) {
        if (path == null || path.isBlank()) {
            return false;
        }
        return EXCLUDED_PREFIXES.stream().noneMatch(path::startsWith);
    }

    private boolean isListResourceEndpoint(HandlerMethod handlerMethod) {
        return AnnotatedElementUtils.findMergedAnnotation(
                handlerMethod.getMethod(), ListResourceEndpoint.class) != null
            || AnnotatedElementUtils.findMergedAnnotation(
                handlerMethod.getBeanType(), ListResourceEndpoint.class) != null;
    }

    private String moduleLabel(String className) {
        if (className.contains(".module.education.")) {
            return "业务模块";
        }
        if (className.contains(".module.organization.")) {
            return "组织与场地";
        }
        if (className.contains(".core.")) {
            return "平台底座";
        }
        return "其他模块";
    }
}