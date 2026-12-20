package com.cornerstone.core.auth;

import com.cornerstone.core.auth.scope.DataScopeAssignment;
import com.cornerstone.core.auth.scope.DataScopeContext;
import com.cornerstone.core.auth.scope.DataScopeLevel;
import com.cornerstone.core.auth.scope.DataScopeSnapshotResolver;
import com.cornerstone.core.auth.scope.ResolvedDataScope;
import com.cornerstone.core.auth.scope.RoleDataScopeAssignmentExpander;
import com.cornerstone.core.auth.scope.RoleDataScopeResolver;
import com.cornerstone.core.auth.scope.RoleSchemeAssignment;
import com.cornerstone.core.system.service.RoleDataScopeSchemeService;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DataScopeSnapshotResolverTest {

    private static final Long INSTITUTION_ID = 7L;

    private final RoleDataScopeSchemeService schemeService = mock(RoleDataScopeSchemeService.class);
    private final RoleDataScopeResolver classResolver = mock(RoleDataScopeResolver.class);

    private DataScopeSnapshotResolver resolver(RoleDataScopeAssignmentExpander expander) {
        return new DataScopeSnapshotResolver(schemeService, List.of(classResolver),
            expander == null ? List.of() : List.of(expander));
    }

    private void schemeParticipates(Long... roleIds) {
        // mock 默认返回 null，会让参与维度判定对 null key 做 contains 时 NPE
        when(classResolver.dimensionKey()).thenReturn("CLASS");
        Map<Long, Set<String>> byRole = new java.util.LinkedHashMap<>();
        for (Long roleId : roleIds) {
            byRole.put(roleId, Set.of("CLASS"));
        }
        when(schemeService.resolveForRoles(any(), any()))
            .thenReturn(new RoleSchemeAssignment(false, byRole));
    }

    @Test
    void platformAdminShortCircuitsToUnrestricted() {
        schemeParticipates(1L);

        assertTrue(resolver(null).resolveLoginSnapshot(context(), Set.of("PLATFORM_ADMIN"), "admin").isEmpty());
        assertTrue(resolver(null).resolveDetailed(context(), Set.of("PLATFORM_ADMIN"), "admin").isEmpty());
        verify(classResolver, never()).resolve(any());
    }

    @Test
    void loginSnapshotKeepsRelatedLevelUnexpanded() {
        // 登录快照绝不能把 RELATED 烤成具体班级：否则换班后要重新登录才生效
        schemeParticipates(1L);
        when(classResolver.resolve(any())).thenReturn(
            new ResolvedDataScope("CLASS", DataScopeLevel.RELATED, true, Set.of()));
        DataScopeSnapshotResolver expanderAware = resolver(new RoleDataScopeAssignmentExpander() {
            @Override
            public String dimensionKey() {
                return "CLASS";
            }

            @Override
            public DataScopeAssignment expand(DataScopeContext context, DataScopeAssignment assignment) {
                return new DataScopeAssignment(DataScopeLevel.CUSTOM, Set.of(101L));
            }
        });

        Map<String, DataScopeAssignment> snapshot =
            expanderAware.resolveLoginSnapshot(context(), Set.of("TEACHER"), "admin");

        assertEquals(DataScopeLevel.RELATED, snapshot.get("CLASS").level());
        assertEquals(Set.of(), snapshot.get("CLASS").values());
    }

    @Test
    void detailedResolutionExpandsRelatedForInsight() {
        schemeParticipates(1L);
        when(classResolver.resolve(any())).thenReturn(
            new ResolvedDataScope("CLASS", DataScopeLevel.RELATED, true, Set.of()));
        DataScopeSnapshotResolver expanderAware = resolver(new RoleDataScopeAssignmentExpander() {
            @Override
            public String dimensionKey() {
                return "CLASS";
            }

            @Override
            public DataScopeAssignment expand(DataScopeContext context, DataScopeAssignment assignment) {
                return new DataScopeAssignment(DataScopeLevel.CUSTOM, Set.of(101L, 102L));
            }
        });

        List<DataScopeSnapshotResolver.DimensionResolution> resolutions =
            expanderAware.resolveDetailed(context(), Set.of("TEACHER"), "admin");

        assertEquals(1, resolutions.size());
        assertEquals(DataScopeLevel.RELATED, resolutions.get(0).combined().level());
        assertEquals(Set.of(101L, 102L), resolutions.get(0).finalAssignment().values());
        assertTrue(resolutions.get(0).restricted());
    }

    @Test
    void unconfiguredParticipatingRoleIsReported() {
        schemeParticipates(1L, 2L);
        // 角色 1 单独解析=受限白名单；角色 2 单独解析=未配置（null）；整体合并因角色 2 未配置=不限制
        when(classResolver.resolve(any())).thenAnswer(invocation -> {
            DataScopeContext ctx = invocation.getArgument(0);
            Set<Long> roleIds = Set.copyOf(ctx.roleIds());
            if (roleIds.equals(Set.of(1L))) {
                return new ResolvedDataScope("CLASS", DataScopeLevel.CUSTOM, true, Set.of(101L));
            }
            if (roleIds.equals(Set.of(2L))) {
                return null;
            }
            return null;
        });

        List<DataScopeSnapshotResolver.DimensionResolution> resolutions =
            resolver(null).resolveDetailed(context(), Set.of("A", "B"), "admin");

        assertEquals(1, resolutions.size());
        assertNull(resolutions.get(0).combined());
        assertEquals(Set.of(2L), resolutions.get(0).unconfiguredRoleIds());
    }

    @Test
    void dimensionSkippedWhenNoRoleParticipates() {
        when(classResolver.dimensionKey()).thenReturn("CLASS");
        when(schemeService.resolveForRoles(any(), any()))
            .thenReturn(new RoleSchemeAssignment(false, Map.of()));

        assertTrue(resolver(null).resolveDetailed(context(), Set.of("TEACHER"), "admin").isEmpty());
        verify(classResolver, never()).resolve(any());
    }

    private static DataScopeContext context() {
        return new DataScopeContext(9L, INSTITUTION_ID, null, List.of(1L, 2L));
    }
}
