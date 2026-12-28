package com.cornerstone.core.auth;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.auth.list.MiniappUserScopeGuard;
import com.cornerstone.core.auth.scope.DataScopeAssignment;
import com.cornerstone.core.auth.scope.DataScopeLevel;
import com.cornerstone.core.common.model.QueryDefinition;
import com.cornerstone.core.system.list.ListQueryContext;
import com.cornerstone.core.auth.domain.UserAccountEntity;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 小程序账号通用列表前置校验 hook：无条件收窄注册来源为 WECHAT_MINIAPP，
 * 机构/部门数据范围与旧分页接口 applyDataScope 同口径（平台管理员恒不收窄，
 * 未配置范围不追加条件）。伪造请求参数不能翻出后台账号。
 */
class MiniappUserScopeGuardTest {

    private final MiniappUserScopeGuard guard = new MiniappUserScopeGuard();

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void alwaysNarrowsToWechatMiniappRegisterSource() {
        QueryWrapper<Object> wrapper = new QueryWrapper<>();

        assertTrue(guard.apply(context(wrapper)));

        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("register_source ="), sql);
        assertTrue(wrapper.getParamNameValuePairs().containsValue("WECHAT_MINIAPP"), sql);
    }

    @Test
    void registerSourceNarrowingAppliesRegardlessOfRequestParams() {
        QueryWrapper<Object> wrapper = new QueryWrapper<>();

        // hook 不读请求参数:伪造 registerSource=ADMIN 也改变不了权威等值条件
        assertTrue(guard.apply(context(wrapper, Map.of("registerSource", "ADMIN"))));

        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("register_source ="), sql);
        // 参数值里只有 WECHAT_MINIAPP 一个字符串值,没有 ADMIN
        assertTrue(wrapper.getParamNameValuePairs().values().stream()
            .filter(String.class::isInstance)
            .map(String.class::cast)
            .allMatch("WECHAT_MINIAPP"::equals));
    }

    @Test
    void platformAdminKeepsUnrestrictedInstitutionScope() {
        authenticate(1L, 9L, Set.of("PLATFORM_ADMIN"), Map.of());

        QueryWrapper<Object> wrapper = new QueryWrapper<>();

        assertTrue(guard.apply(context(wrapper)));
        String sql = wrapper.getSqlSegment();
        // 只剩 register_source 一条等值,机构维度不追加
        assertTrue(sql.contains("register_source ="), sql);
        assertTrue(!sql.contains("institution_id"), sql);
        assertTrue(!sql.contains("department_id"), sql);
    }

    @Test
    void orgLevelWithoutAssignmentNarrowsToOwnInstitution() {
        authenticate(1L, 9L, Set.of("ORG_ADMIN"), Map.of());

        QueryWrapper<Object> wrapper = new QueryWrapper<>();

        assertTrue(guard.apply(context(wrapper)));
        String sql = wrapper.getSqlSegment();
        // register_source 等值 + 机构维度按登录机构等值(未配置时企业级收口到本机构)
        assertTrue(sql.contains("register_source ="), sql);
        assertTrue(sql.contains("institution_id ="), sql);
        assertTrue(!sql.contains("department_id"), sql);
    }

    @Test
    void departmentLevelAssignmentAddsDepartmentCondition() {
        // 部门级:配置了 DEPARTMENT 维度范围才叠加部门条件,与旧接口 applyDataScope 一致;
        // 部门级以登录账号所属部门为锚点,锚点缺失时按拒绝处理
        authenticate(1L, 9L, 5L, Set.of("ORG_ADMIN"),
            Map.of("DEPARTMENT", new DataScopeAssignment(DataScopeLevel.DEPT, Set.of())));

        QueryWrapper<Object> wrapper = new QueryWrapper<>();

        assertTrue(guard.apply(context(wrapper)));
        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("register_source ="), sql);
        assertTrue(sql.contains("institution_id ="), sql);
        assertTrue(sql.contains("department_id ="), sql);
    }

    private ListQueryContext context(QueryWrapper<Object> wrapper) {
        return context(wrapper, Map.of());
    }

    private ListQueryContext context(QueryWrapper<Object> wrapper, Map<String, String> params) {
        QueryDefinition<Object> definition = cast(QueryDefinition.open(UserAccountEntity.class));
        return new ListQueryContext("system-users-miniapp", null, definition, wrapper,
            params, null);
    }

    @SuppressWarnings("unchecked")
    private static QueryDefinition<Object> cast(QueryDefinition<?> definition) {
        return (QueryDefinition<Object>) definition;
    }

    private void authenticate(Long userId, Long orgId, Set<String> roles,
                              Map<String, DataScopeAssignment> dataScopes) {
        authenticate(userId, orgId, null, roles, dataScopes);
    }

    private void authenticate(Long userId, Long orgId, Long departmentId, Set<String> roles,
                              Map<String, DataScopeAssignment> dataScopes) {
        AuthenticatedUser user = new AuthenticatedUser(userId, orgId, "operator", roles,
            Boolean.FALSE, "admin", null, null, departmentId, dataScopes, null, null);
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }
}
