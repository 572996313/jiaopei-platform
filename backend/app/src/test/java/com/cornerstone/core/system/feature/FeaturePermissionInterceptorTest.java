package com.cornerstone.core.system.feature;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.system.feature.ListResourceEndpoint;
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
 * 旧令牌口径：升级前签发的会话（无 featureIds）读接口放行、写接口一律要求重新登录。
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
    void oldSessionCanReadButNeverWrite() {
        authenticate(null);

        // 绑定/未绑定接口的读都放行：12h 令牌窗口期内已打开的页面继续可浏览
        assertThat(preHandle("boundPlain", "GET")).isTrue();
        assertThat(preHandle("unboundPlain", "GET")).isTrue();

        // 写一律要求重新登录：绑定接口不能让旧令牌按旧快照继续操作
        assertThatThrownBy(() -> preHandle("boundPlain", "POST"))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("重新登录");
        // 未纳管的写接口更不能放行
        assertThatThrownBy(() -> preHandle("unboundPlain", "POST"))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("重新登录");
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
        // 旧会话对通用列表接口：绑定资源读放行（口径同普通读接口），未绑定资源仍然失败关闭
        assertThat(preHandleAt("listResource", "GET",
            "/api/system/lists/organization-campuses/list")).isTrue();
        assertThatThrownBy(() -> preHandleAt("listResource", "GET",
            "/api/system/lists/organization-classrooms/list"))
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

        @FeatureApi("test-feature")
        public void boundPlain() {
        }

        public void unboundPlain() {
        }

        @ListResourceEndpoint
        public void listResource() {
        }
    }
}
