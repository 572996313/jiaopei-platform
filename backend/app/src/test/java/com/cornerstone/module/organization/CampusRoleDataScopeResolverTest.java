package com.cornerstone.module.organization;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.auth.domain.RoleDataScopeEntity;
import com.cornerstone.core.auth.mapper.RoleDataScopeMapper;
import com.cornerstone.core.auth.scope.DataScopeContext;
import com.cornerstone.core.auth.scope.DataScopeLevel;
import com.cornerstone.core.auth.scope.ResolvedDataScope;
import com.cornerstone.core.auth.scope.RoleDataScopeRowLoader;
import com.cornerstone.core.tenant.domain.InstitutionEntity;
import com.cornerstone.core.tenant.mapper.InstitutionMapper;
import com.cornerstone.module.organization.service.support.CampusRoleDataScopeResolver;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CampusRoleDataScopeResolverTest {

    private static final Long INSTITUTION_ID = 7L;
    private static final Long PARENT_ID = 3L;

    private final RoleDataScopeMapper mapper = mock(RoleDataScopeMapper.class);
    private final InstitutionMapper institutionMapper = mock(InstitutionMapper.class);
    private final CampusRoleDataScopeResolver resolver =
        new CampusRoleDataScopeResolver(new RoleDataScopeRowLoader(mapper, institutionMapper));

    @Test
    void noRowsMeansUnrestricted() {
        stubInstitution("/1/3/7/");
        when(mapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of());

        assertNull(resolver.resolve(context(List.of(1L))));
    }

    @Test
    void explicitAllLevelMeansUnrestricted() {
        stubInstitution("/1/3/7/");
        when(mapper.selectList(any(LambdaQueryWrapper.class)))
            .thenReturn(List.of(row(1L, INSTITUTION_ID, 0L, DataScopeLevel.ALL)));

        assertNull(resolver.resolve(context(List.of(1L))));
    }

    @Test
    void singleRoleWhitelistIsRestricted() {
        stubInstitution("/1/3/7/");
        when(mapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(
            row(1L, INSTITUTION_ID, 11L, DataScopeLevel.CUSTOM),
            row(1L, INSTITUTION_ID, 12L, DataScopeLevel.CUSTOM)));

        ResolvedDataScope scope = resolver.resolve(context(List.of(1L)));

        assertTrue(scope.restricted());
        assertEquals("CAMPUS", scope.dimensionKey());
        assertEquals(DataScopeLevel.CUSTOM, scope.level());
        assertEquals(Set.of(11L, 12L), scope.values());
    }

    @Test
    void multipleRolesAreUnioned() {
        stubInstitution("/1/3/7/");
        when(mapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(
            row(1L, INSTITUTION_ID, 11L, DataScopeLevel.CUSTOM),
            row(2L, INSTITUTION_ID, 12L, DataScopeLevel.CUSTOM)));

        ResolvedDataScope scope = resolver.resolve(context(List.of(1L, 2L)));

        assertEquals(Set.of(11L, 12L), scope.values());
    }

    @Test
    void anyUnconfiguredRoleRelaxesTheWholeUser() {
        // 并集口径：一张"没配置"的牌就是全开，不能只按已配置的角色收窄
        stubInstitution("/1/3/7/");
        when(mapper.selectList(any(LambdaQueryWrapper.class)))
            .thenReturn(List.of(row(1L, INSTITUTION_ID, 11L, DataScopeLevel.CUSTOM)));

        assertNull(resolver.resolve(context(List.of(1L, 2L))));
    }

    @Test
    void inheritedConfigurationFromParentInstitutionApplies() {
        // 角色由上级组织配置，下级机构用户继承；否则"集团配了范围，分公司仍然看全部"
        stubInstitution("/1/3/7/");
        when(mapper.selectList(any(LambdaQueryWrapper.class)))
            .thenReturn(List.of(row(1L, PARENT_ID, 11L, DataScopeLevel.CUSTOM)));

        ResolvedDataScope scope = resolver.resolve(context(List.of(1L)));

        assertTrue(scope.restricted());
        assertEquals(Set.of(11L), scope.values());
    }

    @Test
    void nearestInstitutionOverridesParent() {
        // 下级机构自己配置过就用自己的，不能与上级合并
        stubInstitution("/1/3/7/");
        when(mapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(
            row(1L, PARENT_ID, 11L, DataScopeLevel.CUSTOM),
            row(1L, INSTITUTION_ID, 12L, DataScopeLevel.CUSTOM)));

        ResolvedDataScope scope = resolver.resolve(context(List.of(1L)));

        assertEquals(Set.of(12L), scope.values());
    }

    @Test
    void emptyRoleListOrInstitutionIsUnrestricted() {
        assertNull(resolver.resolve(context(List.of())));
        assertNull(resolver.resolve(new DataScopeContext(1L, null, null, List.of(1L))));
    }

    private void stubInstitution(String orgPath) {
        InstitutionEntity institution = new InstitutionEntity();
        institution.setId(INSTITUTION_ID);
        institution.setOrgPath(orgPath);
        when(institutionMapper.selectById(INSTITUTION_ID)).thenReturn(institution);
    }

    private static DataScopeContext context(List<Long> roleIds) {
        return new DataScopeContext(1L, INSTITUTION_ID, null, roleIds);
    }

    private static RoleDataScopeEntity row(Long roleId, Long institutionId, Long scopeValue, String level) {
        RoleDataScopeEntity entity = new RoleDataScopeEntity();
        entity.setRoleId(roleId);
        entity.setInstitutionId(institutionId);
        entity.setScopeType("CAMPUS");
        entity.setScopeValue(scopeValue);
        entity.setScopeLevel(level);
        return entity;
    }
}
