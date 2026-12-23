package com.cornerstone.core.auth.scope;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 注册表叠加页面配置：懒加载、刷新、与代码声明冲突时报错。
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
    void overlayOverridesCodeDeclaredResourceAndClearRestoresDefault() {
        List<DataScopeResource> configured = new ArrayList<>();
        DataScopeResourceRegistry registry = new DataScopeResourceRegistry(
            List.of(contributor("jp_campus")), () -> List.copyOf(configured));

        DataScopeResource codeDefault = registry.require("jp_campus");
        assertEquals("campus_id", codeDefault.bindings().get(0).column());
        assertTrue(registry.isCodeDeclared("jp_campus"));
        assertTrue(registry.findCode("jp_campus").isPresent());

        configured.add(new DataScopeResource("jp_campus", "校区", List.of(
            new DataScopeBinding("CAMPUS", "id", DataScopeColumnMode.DIRECT))));
        registry.refresh();
        assertEquals("id", registry.require("jp_campus").bindings().get(0).column());

        configured.clear();
        registry.refresh();
        assertEquals("campus_id", registry.require("jp_campus").bindings().get(0).column());
    }

    @Test
    void codeDeclaredResourceIsExposedByDefault() {
        DataScopeResourceRegistry registry = new DataScopeResourceRegistry(
            List.of(contributor("jp_campus")));
        assertTrue(registry.isCodeDeclared("jp_campus"));
        assertTrue(registry.find("jp_campus").isPresent());
        assertTrue(!registry.isCodeDeclared("demo_table"));
    }

    private static DataScopeResource resource(String key) {
        return new DataScopeResource(key, "演示表", List.of(
            new DataScopeBinding("CAMPUS", "campus_id", DataScopeColumnMode.DIRECT)));
    }

    private static DataScopeResourceContributor contributor(String key) {
        DataScopeResource resource = resource(key);
        return () -> List.of(resource);
    }
}
