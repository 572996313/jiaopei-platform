package com.cornerstone.core.system;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.auth.domain.RoleDataScopeEntity;
import com.cornerstone.core.auth.domain.RoleEntity;
import com.cornerstone.core.auth.mapper.RoleDataScopeMapper;
import com.cornerstone.core.auth.mapper.RoleMapper;
import com.cornerstone.core.auth.scope.DataScopeLevel;
import com.cornerstone.core.auth.scope.RoleDataScopeDimension;
import com.cornerstone.core.auth.scope.RoleDataScopeLevel;
import com.cornerstone.core.auth.scope.RoleSchemeResolution;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.system.dto.RoleDataScopeUpdate;
import com.cornerstone.core.system.dto.RoleDataScopeView;
import com.cornerstone.core.system.service.RoleDataScopeSchemeService;
import com.cornerstone.core.system.service.impl.RoleDataScopeServiceImpl;
import com.cornerstone.core.tenant.mapper.InstitutionMapper;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RoleDataScopeServiceImplTest {

    private static final Long ROLE_ID = 3L;
    private static final Long INSTITUTION_ID = 7L;

    private final RoleDataScopeMapper scopeMapper = mock(RoleDataScopeMapper.class);
    private final RoleMapper roleMapper = mock(RoleMapper.class);
    private final InstitutionMapper institutionMapper = mock(InstitutionMapper.class);
    private final RoleDataScopeDimension dimension = mock(RoleDataScopeDimension.class);
    private final RoleDataScopeSchemeService schemeService = mock(RoleDataScopeSchemeService.class);
    private RoleDataScopeServiceImpl service;

    @BeforeEach
    void setUp() {
        when(dimension.dimensionKey()).thenReturn("CAMPUS");
        when(dimension.dimensionLabel()).thenReturn("可访问校区");
        when(dimension.levels()).thenReturn(List.of(
            new RoleDataScopeLevel(DataScopeLevel.ALL, "全部校区", Boolean.FALSE),
            new RoleDataScopeLevel(DataScopeLevel.CUSTOM, "指定校区", Boolean.TRUE)));
        when(dimension.options(INSTITUTION_ID)).thenReturn(List.of());
        // 历史兜底方案：所有维度参与，保持本用例聚焦于档位与存储逻辑
        when(schemeService.describe(any(), anyLong())).thenReturn(RoleSchemeResolution.legacy());
        when(schemeService.resolveForRole(anyLong())).thenReturn(RoleSchemeResolution.legacy());
        service = new RoleDataScopeServiceImpl(scopeMapper, roleMapper, institutionMapper, List.of(dimension),
            schemeService);
        RoleEntity role = new RoleEntity();
        role.setId(ROLE_ID);
        when(roleMapper.selectById(ROLE_ID)).thenReturn(role);
        authenticate(INSTITUTION_ID, Set.of("ORG_ADMIN"));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void unconfiguredRoleReadsAsAllLevel() {
        when(scopeMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of());

        List<RoleDataScopeView> views = service.list(ROLE_ID, null);

        assertEquals(1, views.size());
        RoleDataScopeView view = views.getFirst();
        assertEquals(DataScopeLevel.ALL, view.scopeLevel());
        assertFalse(view.configured());
        assertTrue(view.values().isEmpty());
    }

    @Test
    void allLevelPersistsOnlyTheSentinelRow() {
        service.replace(ROLE_ID, null,
            List.of(new RoleDataScopeUpdate("CAMPUS", DataScopeLevel.ALL, List.of())));

        verify(scopeMapper).physicalDelete(ROLE_ID, INSTITUTION_ID, "CAMPUS");
        ArgumentCaptor<RoleDataScopeEntity> captor = ArgumentCaptor.forClass(RoleDataScopeEntity.class);
        verify(scopeMapper, times(1)).insert(captor.capture());
        assertEquals(0L, captor.getValue().getScopeValue());
        assertEquals(INSTITUTION_ID, captor.getValue().getInstitutionId());
        assertEquals(DataScopeLevel.ALL, captor.getValue().getScopeLevel());
    }

    @Test
    void customLevelWritesEachSelectedCampus() {
        service.replace(ROLE_ID, null,
            List.of(new RoleDataScopeUpdate("CAMPUS", DataScopeLevel.CUSTOM, List.of(11L, 12L, 11L))));

        verify(dimension).validate(INSTITUTION_ID, List.of(11L, 12L));
        ArgumentCaptor<RoleDataScopeEntity> captor = ArgumentCaptor.forClass(RoleDataScopeEntity.class);
        verify(scopeMapper, times(2)).insert(captor.capture());
        assertEquals(List.of(11L, 12L), captor.getAllValues().stream()
            .map(RoleDataScopeEntity::getScopeValue).toList());
        assertEquals(List.of(DataScopeLevel.CUSTOM, DataScopeLevel.CUSTOM), captor.getAllValues().stream()
            .map(RoleDataScopeEntity::getScopeLevel).toList());
    }

    @Test
    void emptyAndSentinelCustomValuesAreRejected() {
        assertCode(ResultCode.BAD_REQUEST, () -> service.replace(ROLE_ID, null,
            List.of(new RoleDataScopeUpdate("CAMPUS", DataScopeLevel.CUSTOM, List.of()))));
        assertCode(ResultCode.BAD_REQUEST, () -> service.replace(ROLE_ID, null,
            List.of(new RoleDataScopeUpdate("CAMPUS", DataScopeLevel.CUSTOM, List.of(0L)))));
        assertCode(ResultCode.BAD_REQUEST, () -> service.replace(ROLE_ID, null,
            List.of(new RoleDataScopeUpdate("CAMPUS", DataScopeLevel.ALL, List.of(11L)))));
    }

    @Test
    void levelNotOfferedByDimensionIsRejected() {
        // 校区维度只开放「全部/自定义」，部门级即使档位合法也不能保存
        assertCode(ResultCode.BAD_REQUEST, () -> service.replace(ROLE_ID, null,
            List.of(new RoleDataScopeUpdate("CAMPUS", DataScopeLevel.DEPT, List.of()))));
    }

    @Test
    void unknownDimensionAndDuplicateDimensionAreRejected() {
        assertCode(ResultCode.BAD_REQUEST, () -> service.replace(ROLE_ID, null,
            List.of(new RoleDataScopeUpdate("REGION", DataScopeLevel.ALL, List.of()))));
        assertCode(ResultCode.BAD_REQUEST, () -> service.replace(ROLE_ID, null, List.of(
            new RoleDataScopeUpdate("CAMPUS", DataScopeLevel.ALL, List.of()),
            new RoleDataScopeUpdate("CAMPUS", DataScopeLevel.CUSTOM, List.of(11L)))));
    }

    @Test
    void dimensionOutsideSchemeIsRejected() {
        // 方案只包含组织维度时，校区维度的授权行写进去也不会被运行时读取，保存阶段直接拒绝
        when(schemeService.resolveForRole(ROLE_ID)).thenReturn(
            new RoleSchemeResolution("ORG_ONLY", "仅组织范围", "只按组织收口", false, List.of("ORG"), false));

        assertCode(ResultCode.BAD_REQUEST, () -> service.replace(ROLE_ID, null,
            List.of(new RoleDataScopeUpdate("CAMPUS", DataScopeLevel.ALL, List.of()))));

        verify(scopeMapper, never()).insert(any(RoleDataScopeEntity.class));
    }

    @Test
    void listHidesDimensionsOutsideScheme() {
        when(schemeService.describe(any(), anyLong())).thenReturn(
            new RoleSchemeResolution("MINIAPP_BINDING", "家长/学生端", "按绑定关系查看", false, List.of(), false));

        assertTrue(service.list(ROLE_ID, null).isEmpty());
    }

    @Test
    void switchingToSchemeWithoutDimensionsClearsStoredRows() {
        RoleEntity role = roleMapper.selectById(ROLE_ID);
        when(schemeService.existsActive("MINIAPP_BINDING")).thenReturn(true);
        when(schemeService.resolveForRole(ROLE_ID)).thenReturn(
            new RoleSchemeResolution("MINIAPP_BINDING", "家长/学生端", "按绑定关系查看", false, List.of(), false));

        service.updateRoleScheme(ROLE_ID, "miniapp_binding");

        assertEquals("MINIAPP_BINDING", role.getDataScopeScheme());
        verify(roleMapper).updateById(role);
        verify(scopeMapper).physicalDeleteAllByRole(ROLE_ID);
        verify(scopeMapper, never()).physicalDeleteExcept(anyLong(), any());
    }

    @Test
    void switchingToNarrowerSchemePrunesOtherDimensions() {
        RoleEntity role = roleMapper.selectById(ROLE_ID);
        when(schemeService.existsActive("ORG_ONLY")).thenReturn(true);
        when(schemeService.resolveForRole(ROLE_ID)).thenReturn(
            new RoleSchemeResolution("ORG_ONLY", "仅组织范围", "只按组织收口", false, List.of("ORG"), false));

        service.updateRoleScheme(ROLE_ID, "ORG_ONLY");

        verify(scopeMapper).physicalDeleteExcept(ROLE_ID, List.of("ORG"));
        verify(scopeMapper, never()).physicalDeleteAllByRole(ROLE_ID);
    }

    @Test
    void unknownSchemeCannotBeMounted() {
        when(schemeService.existsActive("NOT_EXISTS")).thenReturn(false);

        assertCode(ResultCode.BAD_REQUEST, () -> service.updateRoleScheme(ROLE_ID, "NOT_EXISTS"));
        verify(roleMapper, never()).updateById(any(RoleEntity.class));
    }

    @Test
    void ordinaryUserCannotConfigureAnotherInstitution() {        assertCode(ResultCode.FORBIDDEN, () -> service.replace(ROLE_ID, 8L,
            List.of(new RoleDataScopeUpdate("CAMPUS", DataScopeLevel.ALL, List.of()))));

        verify(scopeMapper, never()).physicalDelete(anyLong(), anyLong(), any());
    }

    @Test
    void platformAdminMayConfigureAnyExistingInstitution() {
        authenticate(INSTITUTION_ID, Set.of("PLATFORM_ADMIN"));
        com.cornerstone.core.tenant.domain.InstitutionEntity institution =
            new com.cornerstone.core.tenant.domain.InstitutionEntity();
        institution.setId(8L);
        when(institutionMapper.selectById(8L)).thenReturn(institution);

        service.replace(ROLE_ID, 8L,
            List.of(new RoleDataScopeUpdate("CAMPUS", DataScopeLevel.ALL, List.of())));

        verify(scopeMapper).physicalDelete(eq(ROLE_ID), eq(8L), eq("CAMPUS"));
    }

    private static void assertCode(ResultCode code, org.junit.jupiter.api.function.Executable executable) {
        BusinessException exception = assertThrows(BusinessException.class, executable);
        assertEquals(code, exception.getResultCode());
    }

    private static void authenticate(Long institutionId, Set<String> roles) {
        AuthenticatedUser user = new AuthenticatedUser(1L, institutionId, "admin", roles, Set.of(),
            Boolean.FALSE, "admin");
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }
}
