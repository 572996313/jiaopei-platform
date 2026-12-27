package com.cornerstone.core.tenant;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.common.model.QueryDefinition;
import com.cornerstone.core.system.list.ListQueryContext;
import com.cornerstone.core.tenant.domain.InstitutionEntity;
import com.cornerstone.core.tenant.mapper.InstitutionMapper;
import com.cornerstone.core.tenant.service.support.InstitutionTreeScopeGuard;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

/**
 * 组织架构通用列表前置校验 hook：平台管理员全量、普通账号按 org_path 子树收窄、
 * 无机构/机构行缺失时失败方向收紧。口径与原树接口 listInstitutionTree 一致。
 */
class InstitutionTreeScopeGuardTest {

    private final InstitutionMapper institutionMapper = Mockito.mock(InstitutionMapper.class);
    private final InstitutionTreeScopeGuard guard = new InstitutionTreeScopeGuard(institutionMapper);

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void platformAdminSeesEverythingWithoutCondition() {
        authenticate(1L, 9L, Set.of("PLATFORM_ADMIN"));

        QueryWrapper<Object> wrapper = new QueryWrapper<>();
        boolean proceed = guard.apply(context(wrapper));

        assertTrue(proceed);
        assertTrue(wrapper.isEmptyOfWhere());
        Mockito.verifyNoInteractions(institutionMapper);
    }

    @Test
    void noAuthenticationStaysUnrestrictedForUnitTests() {
        QueryWrapper<Object> wrapper = new QueryWrapper<>();

        assertTrue(guard.apply(context(wrapper)));
        assertTrue(wrapper.isEmptyOfWhere());
    }

    @Test
    void regularAccountIsNarrowedToOwnSubtreeByPath() {
        authenticate(1L, 9L, Set.of("ORG_ADMIN"));
        when(institutionMapper.selectById(9L)).thenReturn(self("/1/9/"));

        QueryWrapper<Object> wrapper = new QueryWrapper<>();
        boolean proceed = guard.apply(context(wrapper));

        assertTrue(proceed);
        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("org_path LIKE"), sql);
        // likeRight 会自动拼 % 后缀，参数值是「路径 + %」
        assertTrue(wrapper.getParamNameValuePairs().containsValue("/1/9/%"), sql);
    }

    @Test
    void missingPathFallsBackToSelfRow() {
        authenticate(1L, 9L, Set.of("ORG_ADMIN"));
        when(institutionMapper.selectById(9L)).thenReturn(self(null));

        QueryWrapper<Object> wrapper = new QueryWrapper<>();
        boolean proceed = guard.apply(context(wrapper));

        assertTrue(proceed);
        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("id ="), sql);
        assertTrue(wrapper.getParamNameValuePairs().containsValue(9L), sql);
    }

    @Test
    void accountWithoutInstitutionSeesNothing() {
        authenticate(1L, null, Set.of("ORG_ADMIN"));

        QueryWrapper<Object> wrapper = new QueryWrapper<>();
        assertFalse(guard.apply(context(wrapper)));
    }

    @Test
    void missingInstitutionRowSeesNothing() {
        authenticate(1L, 9L, Set.of("ORG_ADMIN"));
        when(institutionMapper.selectById(9L)).thenReturn(null);

        assertFalse(guard.apply(context(new QueryWrapper<>())));
    }

    @Test
    void deletedInstitutionRowSeesNothing() {
        authenticate(1L, 9L, Set.of("ORG_ADMIN"));
        InstitutionEntity self = self("/1/9/");
        self.setDeleted(Boolean.TRUE);
        when(institutionMapper.selectById(9L)).thenReturn(self);

        assertFalse(guard.apply(context(new QueryWrapper<>())));
    }

    private ListQueryContext context(QueryWrapper<Object> wrapper) {
        QueryDefinition<Object> definition = cast(QueryDefinition.open(InstitutionEntity.class));
        return new ListQueryContext("system-organizations", null, definition, wrapper,
            java.util.Map.of(), null);
    }

    @SuppressWarnings("unchecked")
    private static QueryDefinition<Object> cast(QueryDefinition<?> definition) {
        return (QueryDefinition<Object>) definition;
    }

    private InstitutionEntity self(String orgPath) {
        InstitutionEntity entity = new InstitutionEntity();
        entity.setId(9L);
        entity.setOrgPath(orgPath);
        return entity;
    }

    private void authenticate(Long userId, Long orgId, Set<String> roles) {
        AuthenticatedUser user = new AuthenticatedUser(userId, orgId, "operator", roles,
            Boolean.FALSE, "admin", null, null, null, null);
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }
}
