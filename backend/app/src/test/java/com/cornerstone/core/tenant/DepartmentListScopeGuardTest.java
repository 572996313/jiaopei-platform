package com.cornerstone.core.tenant;

import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.model.QueryDefinition;
import com.cornerstone.core.system.dto.ListConfigView;
import com.cornerstone.core.system.list.ListQueryContext;
import com.cornerstone.core.system.list.ListQueryGuard;
import com.cornerstone.core.tenant.domain.DepartmentEntity;
import com.cornerstone.core.tenant.service.support.DepartmentListScopeGuard;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 部门通用列表机构语义守卫：复刻原部门树接口 resolveInstitution 的三段口径。
 * 空参数回退登录机构、越机构 403、平台管理员放行任意机构，失败方向必须收紧。
 */
class DepartmentListScopeGuardTest {

    private final ListQueryGuard guard = new DepartmentListScopeGuard();

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void blankParamFallsBackToOwnInstitution() {
        loginAs(new AuthenticatedUser(9L, 7L, "manager", Set.of("ORG_ADMIN"), false, "admin"));

        QueryWrapperSpy spy = context(Map.of());
        boolean proceed = guard.apply(spy.context());

        assertTrue(proceed);
        assertEquals(1, spy.eqCount("institution_id"));
        assertEquals(0, spy.eqCount("id"));
    }

    @Test
    void blankParamWithoutOrgMembershipIsRejected() {
        loginAs(new AuthenticatedUser(9L, null, "no_org", Set.of("ORG_ADMIN"), false, "admin"));

        BusinessException exception = assertThrows(BusinessException.class,
            () -> guard.apply(context(Map.of()).context()));

        assertEquals(ResultCode.FORBIDDEN, exception.getResultCode());
    }

    @Test
    void blankParamFallsBackForPlatformAdminToo() {
        // 旧接口 resolveInstitution 对管理员空参同样回退登录机构，这里保持一致
        loginAs(new AuthenticatedUser(1L, 7L, "admin", Set.of("PLATFORM_ADMIN"), false, "admin"));

        QueryWrapperSpy spy = context(Map.of());

        assertTrue(guard.apply(spy.context()));
        assertEquals(1, spy.eqCount("institution_id"));
    }

    @Test
    void ownInstitutionParamPassesForRegularUser() {
        loginAs(new AuthenticatedUser(9L, 7L, "manager", Set.of("ORG_ADMIN"), false, "admin"));

        QueryWrapperSpy spy = context(Map.of("institutionId", "7"));

        assertTrue(guard.apply(spy.context()));
        assertEquals(1, spy.eqCount("institution_id"));
    }

    @Test
    void foreignInstitutionParamIsRejectedForRegularUser() {
        loginAs(new AuthenticatedUser(9L, 7L, "manager", Set.of("ORG_ADMIN"), false, "admin"));

        BusinessException exception = assertThrows(BusinessException.class,
            () -> guard.apply(context(Map.of("institutionId", "8")).context()));

        assertEquals(ResultCode.FORBIDDEN, exception.getResultCode());
    }

    @Test
    void anyInstitutionParamPassesForPlatformAdmin() {
        loginAs(new AuthenticatedUser(1L, 7L, "admin", Set.of("PLATFORM_ADMIN"), false, "admin"));

        QueryWrapperSpy spy = context(Map.of("institutionId", "8"));

        assertTrue(guard.apply(spy.context()));
        assertEquals(1, spy.eqCount("institution_id"));
    }

    @Test
    void missingLoginStateLetsCallerHandleAuth() {
        // 无登录态由过滤器/登录检查兜底，守卫不重复处理
        assertTrue(guard.apply(context(Map.of()).context()));
    }

    /* ---------------- helpers ---------------- */

    private void loginAs(AuthenticatedUser user) {
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }

    private QueryWrapperSpy context(Map<String, String> params) {
        @SuppressWarnings("unchecked")
        QueryDefinition<Object> definition = (QueryDefinition<Object>) (QueryDefinition<?>)
            QueryDefinition.open(DepartmentEntity.class);
        ListConfigView config = new ListConfigView(1022L, "system-departments", "部门管理",
            "system_department", "/system/lists/system-departments/list", "sys_department",
            null, null, 20, "[]", "[]", null, null, null, null, null, "active", null);
        return new QueryWrapperSpy(new ListQueryContext("system-departments", config,
            definition, definition.newWrapper(), params, null));
    }

    /** 记录 wrapper 上等值条件的列名与次数，避免解析整段 SQL 断言 */
    private record QueryWrapperSpy(ListQueryContext context) {

        com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Object> wrapper() {
            return (com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Object>)
                context.wrapper();
        }

        /** 数 wrapper 里对某列的 eq 条件个数（本守卫只会追加 0 或 1 个等值） */
        int eqCount(String column) {
            String segment = wrapper().getExpression().getSqlSegment();
            if (segment == null) {
                return 0;
            }
            java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("\\b" + column + "\\s*=").matcher(segment);
            int count = 0;
            while (matcher.find()) {
                count++;
            }
            return count;
        }
    }
}
