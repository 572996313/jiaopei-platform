package com.cornerstone.core.auth.aspect;

import com.cornerstone.core.auth.annotation.RequiresPermission;
import com.cornerstone.core.auth.context.AuthContext;
import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.auth.exception.PermissionDeniedException;
import com.cornerstone.core.auth.service.PermissionService;
import com.cornerstone.core.system.feature.FeaturePermissionInterceptor;
import jakarta.servlet.http.HttpServletRequest;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Aspect
@Component
public class PermissionGuardAspect {

    private final PermissionService permissionService;

    public PermissionGuardAspect(PermissionService permissionService) {
        this.permissionService = permissionService;
    }

    @Before("@annotation(requiresPermission)")
    public void checkMethodPermission(RequiresPermission requiresPermission) {
        verifyPermission(requiresPermission);
    }

    @Before("@within(requiresPermission)")
    public void checkClassPermission(RequiresPermission requiresPermission) {
        verifyPermission(requiresPermission);
    }

    private void verifyPermission(RequiresPermission requiresPermission) {
        // 接口已按页面功能判定通过时不再校验旧权限码：两种模型并存期间，
        // 功能授权是唯一事实源，旧码只负责尚未纳管的接口。
        if (featurePermissionHandled()) {
            return;
        }
        AuthenticatedUser user = AuthContext.requireUser();
        if (!permissionService.hasPermission(user, requiresPermission.value())) {
            throw new PermissionDeniedException(requiresPermission.value());
        }
    }

    private boolean featurePermissionHandled() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes instanceof ServletRequestAttributes servlet) {
            HttpServletRequest request = servlet.getRequest();
            return Boolean.TRUE.equals(request.getAttribute(FeaturePermissionInterceptor.HANDLED_ATTRIBUTE));
        }
        return false;
    }
}
