package com.cornerstone.module.education;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.auth.domain.RoleDataScopeEntity;
import com.cornerstone.core.auth.mapper.RoleDataScopeMapper;
import com.cornerstone.core.auth.scope.DataScopeContext;
import com.cornerstone.core.auth.scope.DataScopeLevel;
import com.cornerstone.core.auth.scope.ResolvedDataScope;
import com.cornerstone.module.education.support.ClassRoleDataScopeResolver;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ClassRoleDataScopeResolverTest {

    private static final Long INSTITUTION_ID = 7L;
    private static final Long PARENT_ID = 3L;

    private final RoleDataScopeMapper mapper = mock(RoleDataScopeMapper.class);
    private final ClassRoleDataScopeResolver resolver = new ClassRoleDataScopeResolver(mapper);

    @Test
    void noRowsMeansUnrestricted() {
        when(mapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of());

        assertNull(resolver.resolve(context(List.of(1L))));
    }

    @Test
    void explicitAllLevelMeansUnrestricted() {
        when(mapper.selectList(any(LambdaQueryWrapper.class)))
            .thenReturn(List.of(row(1L, INSTITUTION_ID, 0L, DataScopeLevel.ALL)));

        assertNull(resolver.resolve(context(List.of(1L))));
    }

    @Test
    void singleRoleWhitelistIsRestricted() {
        when(mapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(
            row(1L, INSTITUTION_ID, 101L, DataScopeLevel.CUSTOM),
            row(1L, INSTITUTION_ID, 102L, DataScopeLevel.CUSTOM)));

        ResolvedDataScope scope = resolver.resolve(context(List.of(1L)));

        assertTrue(scope.restricted());
        assertEquals("CLASS", scope.dimensionKey());
        assertEquals(DataScopeLevel.CUSTOM, scope.level());
        assertEquals(Set.of(101L, 102L), scope.values());
    }

    @Test
    void multipleRolesAreUnioned() {
        when(mapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(
            row(1L, INSTITUTION_ID, 101L, DataScopeLevel.CUSTOM),
            row(2L, INSTITUTION_ID, 102L, DataScopeLevel.CUSTOM)));

        ResolvedDataScope scope = resolver.resolve(context(List.of(1L, 2L)));

        assertEquals(Set.of(101L, 102L), scope.values());
    }

    @Test
    void anyUnconfiguredRoleRelaxesTheWholeUser() {
        when(mapper.selectList(any(LambdaQueryWrapper.class)))
            .thenReturn(List.of(row(1L, INSTITUTION_ID, 101L, DataScopeLevel.CUSTOM)));

        assertNull(resolver.resolve(context(List.of(1L, 2L))));
    }

    @Test
    void parentWhitelistIsNotInheritedAndFailsClosed() {
        // 上级机构配了班级白名单但当前机构没配：绝不沿用上级的班级 ID，也不能退化成「不限制」
        when(mapper.selectList(any(LambdaQueryWrapper.class)))
            .thenReturn(List.of(row(1L, PARENT_ID, 101L, DataScopeLevel.CUSTOM)));

        ResolvedDataScope scope = resolver.resolve(context(List.of(1L)));

        assertTrue(scope.restricted());
        assertEquals(DataScopeLevel.CUSTOM, scope.level());
        assertEquals(Set.of(), scope.values());
    }

    @Test
    void ownInstitutionConfigurationOverridesParent() {
        when(mapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(
            row(1L, PARENT_ID, 101L, DataScopeLevel.CUSTOM),
            row(1L, INSTITUTION_ID, 202L, DataScopeLevel.CUSTOM)));

        ResolvedDataScope scope = resolver.resolve(context(List.of(1L)));

        assertTrue(scope.restricted());
        assertEquals(Set.of(202L), scope.values());
    }

    @Test
    void emptyRoleListOrInstitutionIsUnrestricted() {
        assertNull(resolver.resolve(context(List.of())));
        assertNull(resolver.resolve(new DataScopeContext(1L, null, null, List.of(1L))));
    }

    private static DataScopeContext context(List<Long> roleIds) {
        return new DataScopeContext(1L, INSTITUTION_ID, null, roleIds);
    }

    private static RoleDataScopeEntity row(Long roleId, Long institutionId, Long scopeValue, String level) {
        RoleDataScopeEntity entity = new RoleDataScopeEntity();
        entity.setRoleId(roleId);
        entity.setInstitutionId(institutionId);
        entity.setScopeType("CLASS");
        entity.setScopeValue(scopeValue);
        entity.setScopeLevel(level);
        return entity;
    }
}
