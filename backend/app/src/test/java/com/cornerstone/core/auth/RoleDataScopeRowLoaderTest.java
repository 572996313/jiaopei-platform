package com.cornerstone.core.auth;

import com.cornerstone.core.auth.domain.RoleDataScopeEntity;
import com.cornerstone.core.auth.scope.DataScopeLevel;
import com.cornerstone.core.auth.scope.ResolvedDataScope;
import com.cornerstone.core.auth.scope.RoleDataScopeRowLoader;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 多角色合并口径：档位取最宽、自定义白名单并集叠加。
 *
 * <p>「企业级」不再等价于「不限制」——它只覆盖本机构，而「企业及以下级」还含下级组织，
 * 后者更宽。所以「企业级 + 企业及以下级」必须合并成「企业及以下级」，不能提前返回不限制。</p>
 */
class RoleDataScopeRowLoaderTest {

    private static final String DIMENSION = "ORG";

    @Test
    void orgAndBelowOutranksAllInsteadOfBecomingUnrestricted() {
        Map<Long, List<RoleDataScopeEntity>> rows = Map.of(
            1L, List.of(row(DataScopeLevel.ALL, 0L)),
            2L, List.of(row(DataScopeLevel.ORG_AND_BELOW, 0L)));

        ResolvedDataScope scope = RoleDataScopeRowLoader.combine(DIMENSION, rows, List.of(1L, 2L));

        // 关键断言：结果不是 null（不限制），而是企业及以下级
        assertTrue(scope != null, "企业级 + 企业及以下级 不能合并成不限制");
        assertEquals(DataScopeLevel.ORG_AND_BELOW, scope.level());
        assertTrue(scope.restricted());
        assertTrue(scope.values().isEmpty());
    }

    @Test
    void allAloneStillMeansUnrestricted() {
        Map<Long, List<RoleDataScopeEntity>> rows = Map.of(1L, List.of(row(DataScopeLevel.ALL, 0L)));

        assertNull(RoleDataScopeRowLoader.combine(DIMENSION, rows, List.of(1L)));
    }

    @Test
    void unconfiguredRoleMakesWholeUnionUnrestricted() {
        Map<Long, List<RoleDataScopeEntity>> rows = Map.of(
            1L, List.of(row(DataScopeLevel.DEPT, 0L)));

        // 角色 2 没有授权行 = 未配置 = 不限制，并集因此不限制
        assertNull(RoleDataScopeRowLoader.combine(DIMENSION, rows, List.of(1L, 2L)));
    }

    @Test
    void customWhitelistsAreUnionedAcrossRoles() {
        Map<Long, List<RoleDataScopeEntity>> rows = Map.of(
            1L, List.of(row(DataScopeLevel.CUSTOM, 11L), row(DataScopeLevel.CUSTOM, 12L)),
            2L, List.of(row(DataScopeLevel.CUSTOM, 12L), row(DataScopeLevel.CUSTOM, 13L)));

        ResolvedDataScope scope = RoleDataScopeRowLoader.combine(DIMENSION, rows, List.of(1L, 2L));

        assertEquals(DataScopeLevel.CUSTOM, scope.level());
        assertEquals(Set.of(11L, 12L, 13L), scope.values());
    }

    @Test
    void customWhitelistIsOrEdOnTopOfWiderLevel() {
        Map<Long, List<RoleDataScopeEntity>> rows = Map.of(
            1L, List.of(row(DataScopeLevel.DEPT, 0L)),
            2L, List.of(row(DataScopeLevel.CUSTOM, 11L)));

        ResolvedDataScope scope = RoleDataScopeRowLoader.combine(DIMENSION, rows, List.of(1L, 2L));

        // 档位取更宽的部门级，白名单仍然叠加（可见集合 = 本部门 ∪ 11）
        assertEquals(DataScopeLevel.DEPT, scope.level());
        assertEquals(Set.of(11L), scope.values());
    }

    @Test
    void dirtyLevelFallsBackToNarrowestCustom() {
        Map<Long, List<RoleDataScopeEntity>> rows = Map.of(
            1L, List.of(row("SOMETHING_ELSE", 11L)));

        ResolvedDataScope scope = RoleDataScopeRowLoader.combine(DIMENSION, rows, List.of(1L));

        assertEquals(DataScopeLevel.CUSTOM, scope.level());
        assertEquals(Set.of(11L), scope.values());
    }

    @Test
    void sentinelZeroIsNotAWhitelistValue() {
        Map<Long, List<RoleDataScopeEntity>> rows = Map.of(
            1L, List.of(row(DataScopeLevel.CUSTOM, 0L)));

        ResolvedDataScope scope = RoleDataScopeRowLoader.combine(DIMENSION, rows, List.of(1L));

        assertTrue(scope.values().isEmpty());
    }

    private RoleDataScopeEntity row(String level, Long value) {
        RoleDataScopeEntity row = new RoleDataScopeEntity();
        row.setScopeType(DIMENSION);
        row.setScopeLevel(level);
        row.setScopeValue(value);
        return row;
    }
}
