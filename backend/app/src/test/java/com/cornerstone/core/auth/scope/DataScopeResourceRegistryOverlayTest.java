package com.cornerstone.core.auth.scope;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 注册表配置来源：懒加载、刷新与重复配置报错。
 */
class DataScopeResourceRegistryOverlayTest {

    @Test
    void overlayLoadsLazilyAndRefreshPicksUpChanges() {
        List<DataScopeResource> configured = new ArrayList<>();
        AtomicReference<Integer> loadCount = new AtomicReference<>(0);
        DataScopeResourceOverlayProvider provider = () -> {
            loadCount.updateAndGet(value -> value + 1);
            return List.copyOf(configured);
        };
        DataScopeResourceRegistry registry = new DataScopeResourceRegistry(List.of(), provider);
        assertEquals(0, loadCount.get());

        assertTrue(registry.find("demo_table").isEmpty());
        assertEquals(1, loadCount.get());

        configured.add(resource("demo_table"));
        assertTrue(registry.find("demo_table").isEmpty(), "未刷新前仍用旧快照");

        registry.refresh();
        assertTrue(registry.find("demo_table").isPresent());
        assertEquals("演示表", registry.require("demo_table").label());
        assertEquals(2, loadCount.get());
    }

    @Test
    void configuredResourceReplacesFixedFixtureAndClearRestoresFixture() {
        List<DataScopeResource> configured = new ArrayList<>();
        DataScopeResourceRegistry registry = new DataScopeResourceRegistry(
            List.of(resource("jp_campus")), () -> List.copyOf(configured));

        assertEquals("campus_id", registry.require("jp_campus").bindings().get(0).column());

        configured.add(new DataScopeResource("jp_campus", "校区", List.of(
            new DataScopeBinding("CAMPUS", "id", DataScopeColumnMode.DIRECT))));
        registry.refresh();
        assertEquals("id", registry.require("jp_campus").bindings().get(0).column());

        configured.clear();
        registry.refresh();
        assertEquals("campus_id", registry.require("jp_campus").bindings().get(0).column());
    }

    @Test
    void duplicateConfiguredResourceFailsFast() {
        DataScopeResource resource = resource("demo_table");
        DataScopeResourceRegistry registry = new DataScopeResourceRegistry(
            List.of(), () -> List.of(resource, resource));

        assertThrows(IllegalStateException.class, registry::refresh);
    }

    private static DataScopeResource resource(String key) {
        return new DataScopeResource(key, "演示表", List.of(
            new DataScopeBinding("CAMPUS", "campus_id", DataScopeColumnMode.DIRECT)));
    }
}
