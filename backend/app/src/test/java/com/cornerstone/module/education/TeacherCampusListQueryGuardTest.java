package com.cornerstone.module.education;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.model.QueryDefinition;
import com.cornerstone.core.system.list.ListQueryContext;
import com.cornerstone.module.education.domain.entity.TeacherEntity;
import com.cornerstone.module.education.support.TeacherCampusListQueryGuard;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 教师通用列表前置校验 hook：campusId 是被动等值筛选（不传放行、传了 eq），
 * 受限角色照旧过校区白名单——与旧 listTeachers 的 buildWrapper 同口径。
 */
class TeacherCampusListQueryGuardTest {

    @BeforeAll
    static void initEntityTableInfo() {
        // 单测环境没有 MyBatis 启动流程，手动注册实体元数据，QueryDefinition 才能解析出列名
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, TeacherEntity.class);
    }

    private final TeacherCampusListQueryGuard guard = new TeacherCampusListQueryGuard();

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void withoutCampusParamPassesThrough() {
        QueryWrapper<Object> wrapper = new QueryWrapper<>();

        assertTrue(guard.apply(context(wrapper, Map.of())));
        assertEquals("", wrapper.getSqlSegment());
    }

    @Test
    void campusParamAddsEquality() {
        QueryWrapper<Object> wrapper = new QueryWrapper<>();

        assertTrue(guard.apply(context(wrapper, Map.of("campusId", "2"))));

        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("campus_id ="), sql);
        assertTrue(wrapper.getParamNameValuePairs().containsValue(2L), sql);
    }

    @Test
    void restrictedRoleRejectsCampusOutsideWhitelist() {
        authenticate(Map.of("CAMPUS",
            new com.cornerstone.core.auth.scope.DataScopeAssignment(
                com.cornerstone.core.auth.scope.DataScopeLevel.CUSTOM, Set.of(1L))));

        BusinessException error = assertThrows(BusinessException.class,
            () -> guard.apply(context(new QueryWrapper<>(), Map.of("campusId", "2"))));

        assertEquals(ResultCode.FORBIDDEN, error.getResultCode());
    }

    private ListQueryContext context(QueryWrapper<Object> wrapper, Map<String, String> params) {
        QueryDefinition<Object> definition = cast(QueryDefinition.open(TeacherEntity.class));
        return new ListQueryContext("education-teachers", null, definition, wrapper, params, null);
    }

    @SuppressWarnings("unchecked")
    private static QueryDefinition<Object> cast(QueryDefinition<?> definition) {
        return (QueryDefinition<Object>) definition;
    }

    private void authenticate(Map<String, com.cornerstone.core.auth.scope.DataScopeAssignment> dataScopes) {
        AuthenticatedUser user = new AuthenticatedUser(1L, 1L, "operator", Set.of("ORG_ADMIN"),
            Boolean.FALSE, "admin", null, null, null, dataScopes, null, null);
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }
}
