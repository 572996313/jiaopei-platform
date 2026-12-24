package com.cornerstone.core.system.feature;

import com.cornerstone.core.auth.annotation.RequiresPermission;
import com.cornerstone.core.auth.context.AuthContext;
import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

/**
 * 按「接口绑定的功能」判定访问权。
 *
 * <p>规则：</p>
 * <ol>
 *   <li>平台管理员直通；</li>
 *   <li>接口绑定了启用功能：角色功能集合与绑定功能有交集即放行，否则拒绝；</li>
 *   <li>接口未绑定：GET/HEAD 仅需登录；写接口拒绝，提示去「页面功能」纳管；</li>
 *   <li>旧令牌没有 featureIds（升级前签发）时回退到 @RequiresPermission 旧链路，
 *       避免升级瞬间所有在线用户失权。</li>
 * </ol>
 */
@Component
public class FeaturePermissionInterceptor implements HandlerInterceptor {

    /** 标记本请求已由功能链路处理，@RequiresPermission 切面据此跳过旧码校验。 */
    public static final String HANDLED_ATTRIBUTE = "cornerstone.feature.permission.handled";
    private static final String PLATFORM_ADMIN = "PLATFORM_ADMIN";

    private final ObjectProvider<FeaturePermissionCache> permissionCacheProvider;

    /** WebMvc 切片测试不装配 Mapper，缓存缺失时本拦截器自然退化为不介入。 */
    public FeaturePermissionInterceptor(ObjectProvider<FeaturePermissionCache> permissionCacheProvider) {
        this.permissionCacheProvider = permissionCacheProvider;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        FeaturePermissionCache permissionCache = permissionCacheProvider.getIfAvailable();
        if (permissionCache == null) {
            return true;
        }
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }
        String requestPath = request.getRequestURI();
        if (!requestPath.startsWith("/api/") || requestPath.startsWith("/api/auth")) {
            return true;
        }
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        Optional<AuthenticatedUser> currentUser = AuthContext.currentUser();
        if (currentUser.isEmpty()) {
            // 公开接口由 SecurityConfig 放行；这里不额外拦截，避免把未登录访问伪装成功能未授权
            return true;
        }
        AuthenticatedUser user = currentUser.get();
        if (user.roles() != null && user.roles().contains(PLATFORM_ADMIN)) {
            request.setAttribute(HANDLED_ATTRIBUTE, Boolean.TRUE);
            return true;
        }

        boolean listResourceEndpoint = isListResourceEndpoint(handlerMethod);
        String resourceCode = listResourceEndpoint ? resolveResourceCode(request) : null;
        if (listResourceEndpoint && (resourceCode == null || resourceCode.isBlank())) {
            throw new BusinessException(ResultCode.FORBIDDEN,
                "无法识别列表资源编码，拒绝访问通用列表接口");
        }
        String handlerKey = FeatureEndpointCatalog.handlerKey(handlerMethod);
        Set<Long> boundFeatureIds = listResourceEndpoint
            ? permissionCache.boundFeatureIds(handlerKey, resourceCode)
            : permissionCache.boundFeatureIds(handlerKey);
        if (listResourceEndpoint && boundFeatureIds.isEmpty()) {
            // 通用列表接口所有资源共用一对 handlerKey，未绑定资源必须失败关闭，
            // 不能落到「未绑定 GET 登录即可」的兜底，否则任何登录账号都能读全部配置表。
            if (user.featureIds() == null) {
                throw new BusinessException(ResultCode.FORBIDDEN,
                    "登录会话早于页面功能上线，请重新登录后再操作");
            }
            throw new BusinessException(ResultCode.FORBIDDEN,
                "该列表资源尚未绑定页面功能，请联系管理员在「页面功能」中配置列表资源绑定");
        }
        if (!boundFeatureIds.isEmpty()) {
            if (user.featureIds() == null) {
                // 升级前签发的旧会话：只有接口还带旧权限注解时才回退旧链路；
                // 纯功能接口（没有旧码可判）不能让旧会话白拿，否则旧令牌在有效期内可越权访问新接口。
                if (hasLegacyPermission(handlerMethod)) {
                    return true;
                }
                throw new BusinessException(ResultCode.FORBIDDEN,
                    "登录会话早于页面功能上线，请重新登录后再操作");
            }
            if (user.featureIds().stream().noneMatch(boundFeatureIds::contains)) {
                throw new BusinessException(ResultCode.FORBIDDEN,
                    "未授权该操作，请联系管理员在角色授权中勾选对应功能");
            }
            request.setAttribute(HANDLED_ATTRIBUTE, Boolean.TRUE);
            return true;
        }

        if (user.featureIds() == null) {
            // 旧会话对未绑定接口同样只回退旧注解：未纳管的写接口没有旧码可判时不能放行
            if (!isWriteRequest(request) || hasLegacyPermission(handlerMethod)) {
                return true;
            }
            throw new BusinessException(ResultCode.FORBIDDEN,
                "登录会话早于页面功能上线，请重新登录后再操作");
        }
        if (isWriteRequest(request)) {
            throw new BusinessException(ResultCode.FORBIDDEN,
                "该操作尚未纳入页面功能管理，请联系管理员在「页面功能」中配置接口绑定");
        }
        // 未绑定写接口一律拒绝；读接口只要求登录。若读接口仍带旧注解，则继续交给切面校验旧码，
        // 保证引导器尚未覆盖到的只读接口在过渡期不会失效。
        return true;
    }

    private boolean isWriteRequest(HttpServletRequest request) {
        String method = request.getMethod();
        return !("GET".equalsIgnoreCase(method) || "HEAD".equalsIgnoreCase(method)
            || "OPTIONS".equalsIgnoreCase(method) || "TRACE".equalsIgnoreCase(method));
    }

    private boolean isListResourceEndpoint(HandlerMethod handlerMethod) {
        return AnnotatedElementUtils.findMergedAnnotation(
                handlerMethod.getMethod(), ListResourceEndpoint.class) != null
            || AnnotatedElementUtils.findMergedAnnotation(
                handlerMethod.getBeanType(), ListResourceEndpoint.class) != null;
    }

    /** 从路径变量取 resourceCode；取不到时按 /api/system/lists/{resourceCode}/... 兜底解析。 */
    private String resolveResourceCode(HttpServletRequest request) {
        Object attribute = request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
        if (attribute instanceof Map<?, ?> variables) {
            Object value = variables.get("resourceCode");
            if (value instanceof String text && !text.isBlank()) {
                return text.trim();
            }
        }
        String path = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && path.startsWith(contextPath)) {
            path = path.substring(contextPath.length());
        }
        String prefix = "/api/system/lists/";
        if (path == null || !path.startsWith(prefix)) {
            return null;
        }
        String rest = path.substring(prefix.length());
        int slash = rest.indexOf('/');
        if (slash <= 0) {
            return null;
        }
        return rest.substring(0, slash);
    }

    /** 调试与测试用：处理器是否仍带旧权限注解。 */
    static boolean hasLegacyPermission(HandlerMethod handlerMethod) {
        return AnnotatedElementUtils.findMergedAnnotation(handlerMethod.getMethod(), RequiresPermission.class)
            != null
            || AnnotatedElementUtils.findMergedAnnotation(handlerMethod.getBeanType(), RequiresPermission.class)
            != null;
    }
}