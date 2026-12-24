package com.cornerstone.core.system.feature;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.cornerstone.core.auth.annotation.RequiresPermission;
import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.system.feature.ListResourceEndpoint;
import com.cornerstone.core.common.exception.BusinessException;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.method.HandlerMethod;

/**
 * 过渡期旧会话口径：旧令牌只有在接口仍带旧权限注解时才回退切面，
 * 纯功能接口/未纳管写接口不能因为“没有功能ID”直接放行。
 */
class FeaturePermissionInterceptorTest {

    private final TestController controller = new TestController();
    private FeaturePermissionInterceptor interceptor;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        FeaturePermissionCache cache = new FeaturePermissionCache(null, null) {
            @Override
            public Set<Long> boundFeatureIds(String handlerKey) {
                return handlerKey.contains("unbound")
                    ? Set.of()
                    : Set.of(1L);
            }

            @Override
            public Set<Long> boundFeatureIds(String handlerKey, String resourceCode) {
                return "organization-campuses".equals(resourceCode) ? Set.of(1L) : Set.of();
            }
        };
        ObjectProvider<FeaturePermissionCache> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(cache);
        interceptor = new FeaturePermissionInterceptor(provider);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void oldSessionCanFallBackOnlyWhenLegacyAnnotationExists() {
        authenticate(null);

        assertThat(preHandle("boundLegacyWithCode", "POST")).isTrue();
        assertThatThrownBy(() -> preHandle("boundLegacyWithoutCode", "POST"))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("重新登录");
        assertThatThrownBy(() -> preHandle("boundPlain", "POST"))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("重新登录");
    }

    @Test
    void oldSessionCannotUseUnboundWriteWithoutLegacyCode() {
        authenticate(null);

        assertThatThrownBy(() -> preHandle("unboundPlain", "POST"))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("重新登录");
        assertThat(preHandle("unboundLegacyWithCode", "POST")).isTrue();
        // 读接口仍然只要求登录，旧会话不受影响
        assertThat(preHandle("unboundPlain", "GET")).isTrue();
    }

    @Test
    void newSessionRequiresGrantedFeature() {
        authenticate(Set.of(2L));

        assertThatThrownBy(() -> preHandle("boundPlain", "POST"))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("勾选对应功能");

        authenticate(Set.of(1L));
        assertThat(preHandle("boundPlain", "POST")).isTrue();
        // 未绑定读接口登录即可；未绑定写接口无功能绑定则拒绝
        assertThat(preHandle("unboundPlain", "GET")).isTrue();
        assertThatThrownBy(() -> preHandle("unboundPlain", "POST"))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("页面功能");
    }

    @Test
    void genericListResourceRequiresResourceBindingAndFailsClosed() {
        authenticate(Set.of(1L));
        assertThat(preHandleAt("listResource", "GET",
            "/api/system/lists/organization-campuses/list")).isTrue();

        authenticate(Set.of(2L));
        assertThatThrownBy(() -> preHandleAt("listResource", "GET",
            "/api/system/lists/organization-campuses/list"))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("勾选对应功能");

        // 未绑定资源即使 GET 也失败关闭，不能落到「未绑定读接口登录即可」
        assertThatThrownBy(() -> preHandleAt("listResource", "GET",
            "/api/system/lists/organization-classrooms/list"))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("列表资源尚未绑定");

        authenticate(null);
        assertThatThrownBy(() -> preHandleAt("listResource", "GET",
            "/api/system/lists/organization-classrooms/list"))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("重新登录");
        assertThatThrownBy(() -> preHandleAt("listResource", "GET",
            "/api/system/lists/organization-campuses/list"))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("重新登录");
    }

    private void authenticate(Set<Long> featureIds) {
        AuthenticatedUser user = new AuthenticatedUser(
            1L, 1L, "tester", Set.of("TEACHER"), Set.of(), false, "admin",
            null, null, null, null, featureIds, Set.of());
        UsernamePasswordAuthenticationToken authentication =
            new UsernamePasswordAuthenticationToken(user, "n/a", List.of());
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }

    private boolean preHandle(String methodName, String httpMethod) {
        return preHandleAt(methodName, httpMethod, "/api/test/" + methodName);
    }

    private boolean preHandleAt(String methodName, String httpMethod, String path) {
        try {
            HandlerMethod handlerMethod = new HandlerMethod(controller,
                TestController.class.getMethod(methodName));
            return interceptor.preHandle(
                new MockHttpServletRequest(httpMethod, path),
                new org.springframework.mock.web.MockHttpServletResponse(), handlerMethod);
        } catch (NoSuchMethodException exception) {
            throw new IllegalStateException(exception);
        }
    }

    @SuppressWarnings("unused")
    static class TestController {

        @RequiresPermission("test:legacy")
        public void boundLegacyWithCode() {
        }

        public void boundLegacyWithoutCode() {
        }

        public void boundPlain() {
        }

        public void unboundPlain() {
        }

        @RequiresPermission("test:legacy")
        public void unboundLegacyWithCode() {
        }

        @ListResourceEndpoint
        public void listResource() {
        }
    }
}
