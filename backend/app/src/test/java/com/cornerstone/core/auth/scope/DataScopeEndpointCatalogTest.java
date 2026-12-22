package com.cornerstone.core.auth.scope;

import com.cornerstone.core.auth.annotation.DataScope;
import com.cornerstone.core.system.feature.FeatureEndpointCatalog;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DataScopeEndpointCatalogTest {

    private final DataScopeResource campusResource = new DataScopeResource(
        "jp_campus", "校区",
        List.of(new DataScopeBinding("CAMPUS", "id", DataScopeColumnMode.DIRECT)));
    private final DataScopeResourceContributor contributor = () -> List.of(campusResource);

    @Test
    void scansAnnotatedHandlersAndResolvesResources() throws Exception {
        RequestMappingHandlerMapping handlerMapping = mock(RequestMappingHandlerMapping.class);
        SampleController controller = new SampleController();
        HandlerMethod list = new HandlerMethod(controller, method("list"));
        when(handlerMapping.getHandlerMethods()).thenReturn(Map.of(mock(RequestMappingInfo.class), list));
        DataScopeEndpointCatalog catalog = new DataScopeEndpointCatalog(
            handlerMapping, new DataScopeResourceRegistry(List.of(contributor)));

        String handlerKey = FeatureEndpointCatalog.handlerKey(list);
        DataScopeEndpointDescriptor descriptor = catalog.find(handlerKey).orElseThrow();

        assertEquals(DataScopeMode.AUTO, descriptor.mode());
        assertEquals(1, descriptor.resources().size());
        assertEquals("jp_campus", descriptor.resources().get(0).key());
    }

    @Test
    void explicitModeIsKept() throws Exception {
        RequestMappingHandlerMapping handlerMapping = mock(RequestMappingHandlerMapping.class);
        SampleController controller = new SampleController();
        HandlerMethod explicit = new HandlerMethod(controller, method("explicit"));
        when(handlerMapping.getHandlerMethods())
            .thenReturn(Map.of(mock(RequestMappingInfo.class), explicit));
        DataScopeEndpointCatalog catalog = new DataScopeEndpointCatalog(
            handlerMapping, new DataScopeResourceRegistry(List.of(contributor)));

        DataScopeEndpointDescriptor descriptor = catalog.find(
            FeatureEndpointCatalog.handlerKey(explicit)).orElseThrow();

        assertEquals(DataScopeMode.EXPLICIT, descriptor.mode());
    }

    @Test
    void unknownResourceFailsFast() throws Exception {
        RequestMappingHandlerMapping handlerMapping = mock(RequestMappingHandlerMapping.class);
        SampleController controller = new SampleController();
        HandlerMethod bad = new HandlerMethod(controller, method("bad"));
        when(handlerMapping.getHandlerMethods()).thenReturn(Map.of(mock(RequestMappingInfo.class), bad));
        DataScopeEndpointCatalog catalog = new DataScopeEndpointCatalog(
            handlerMapping, new DataScopeResourceRegistry(List.of(contributor)));

        IllegalStateException error = assertThrows(IllegalStateException.class,
            () -> catalog.find(FeatureEndpointCatalog.handlerKey(bad)));
        assertTrue(error.getMessage().contains("未声明"), error.getMessage());
    }

    private Method method(String name) throws NoSuchMethodException {
        return SampleController.class.getDeclaredMethod(name);
    }

    static class SampleController {

        @DataScope(resources = "jp_campus")
        public void list() {
        }

        @DataScope(resources = "jp_campus", mode = DataScopeMode.EXPLICIT)
        public void explicit() {
        }

        @DataScope(resources = "jp_missing")
        public void bad() {
        }
    }
}
