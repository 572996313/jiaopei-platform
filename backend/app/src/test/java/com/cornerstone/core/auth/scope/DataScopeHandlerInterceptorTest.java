package com.cornerstone.core.auth.scope;

import com.cornerstone.core.auth.annotation.DataScope;
import com.cornerstone.core.system.feature.FeatureEndpointCatalog;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.method.HandlerMethod;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DataScopeHandlerInterceptorTest {

    @AfterEach
    void clearContext() {
        DataScopeContextHolder.clear();
    }

    @Test
    void missingCatalogKeepsContextEmpty() throws Exception {
        ObjectProvider<DataScopeEndpointCatalog> provider = provider(null);
        DataScopeHandlerInterceptor interceptor = new DataScopeHandlerInterceptor(provider);

        boolean proceed = interceptor.preHandle(null, null, handlerMethod());

        assertTrue(proceed);
        assertNull(DataScopeContextHolder.current());
    }

    @Test
    void bindsAnnotationContextAndClearsAfterCompletion() throws Exception {
        HandlerMethod handlerMethod = handlerMethod();
        String handlerKey = FeatureEndpointCatalog.handlerKey(handlerMethod);
        DataScopeResource resource = new DataScopeResource(
            "jp_campus", "校区",
            List.of(new DataScopeBinding("CAMPUS", "id", DataScopeColumnMode.DIRECT)));
        DataScopeEndpointCatalog catalog = mock(DataScopeEndpointCatalog.class);
        when(catalog.find(handlerKey)).thenReturn(Optional.of(new DataScopeEndpointDescriptor(
            handlerKey, DataScopeMode.AUTO, List.of(resource))));
        DataScopeHandlerInterceptor interceptor =
            new DataScopeHandlerInterceptor(provider(catalog));

        boolean proceed = interceptor.preHandle(null, null, handlerMethod);

        assertTrue(proceed);
        DataScopeRequestContext context = DataScopeContextHolder.current();
        assertNotNull(context);
        assertEquals(handlerKey, context.handlerKey());
        assertEquals(DataScopeMode.AUTO, context.mode());
        assertEquals(java.util.Set.of("jp_campus"), context.resources());

        interceptor.afterCompletion(null, null, handlerMethod, null);
        assertNull(DataScopeContextHolder.current());
    }

    @SuppressWarnings("unchecked")
    private ObjectProvider<DataScopeEndpointCatalog> provider(DataScopeEndpointCatalog catalog) {
        ObjectProvider<DataScopeEndpointCatalog> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(catalog);
        return provider;
    }

    private HandlerMethod handlerMethod() throws NoSuchMethodException {
        Method method = SampleController.class.getDeclaredMethod("list");
        return new HandlerMethod(new SampleController(), method);
    }

    static class SampleController {

        @DataScope(resources = "jp_campus")
        public void list() {
        }
    }
}
