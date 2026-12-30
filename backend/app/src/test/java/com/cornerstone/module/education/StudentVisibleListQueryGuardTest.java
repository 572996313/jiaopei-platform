package com.cornerstone.module.education;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.auth.scope.DataScopeAssignment;
import com.cornerstone.core.auth.scope.DataScopeLevel;
import com.cornerstone.core.common.model.QueryDefinition;
import com.cornerstone.core.system.list.ListQueryContext;
import com.cornerstone.module.education.domain.entity.StudentEntity;
import com.cornerstone.module.education.support.StudentVisibleListQueryGuard;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 学员通用列表前置校验 hook：受限角色经班级名册 EXISTS 收窄（校区允许的班级 ∩ 班级白名单），
 * 任一维度白名单为空时直接拒绝，两个维度都未配置不追加条件——与旧 pageStudents 同口径。
 */
class StudentVisibleListQueryGuardTest {

    @BeforeAll
    static void initEntityTableInfo() {
        // 单测环境没有 MyBatis 启动流程，手动注册实体元数据，QueryDefinition 才能解析出列名
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, StudentEntity.class);
    }

    private final StudentVisibleListQueryGuard guard = new StudentVisibleListQueryGuard();

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void restrictedCampusScopeAddsRosterExistsCondition() {
        authenticate(Map.of("CAMPUS", new DataScopeAssignment(DataScopeLevel.CUSTOM, Set.of(1L))));
        QueryWrapper<Object> wrapper = new QueryWrapper<>();

        assertTrue(guard.apply(context(wrapper)));

        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("EXISTS"), sql);
        assertTrue(sql.contains("jp_class_student"), sql);
        assertTrue(sql.contains("jp_class"), sql);
    }

    @Test
    void emptyCampusWhitelistDeniesEverything() {
        authenticate(Map.of("CAMPUS", new DataScopeAssignment(DataScopeLevel.CUSTOM, Set.of())));
        QueryWrapper<Object> wrapper = new QueryWrapper<>();

        assertTrue(guard.apply(context(wrapper)));

        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("1 = 0"), "白名单为空必须直接拒绝：" + sql);
    }

    @Test
    void unrestrictedRolesKeepQueryUnfiltered() {
        authenticate(Map.of());
        QueryWrapper<Object> wrapper = new QueryWrapper<>();

        assertTrue(guard.apply(context(wrapper)));

        // 不受限角色不追加任何条件，交给 ORG_SCOPE 固定过滤
        assertEquals("", wrapper.getSqlSegment());
    }

    private ListQueryContext context(QueryWrapper<Object> wrapper) {
        QueryDefinition<Object> definition = cast(QueryDefinition.open(StudentEntity.class));
        return new ListQueryContext("education-students", null, definition, wrapper, Map.of(), null);
    }

    @SuppressWarnings("unchecked")
    private static QueryDefinition<Object> cast(QueryDefinition<?> definition) {
        return (QueryDefinition<Object>) definition;
    }

    private void authenticate(Map<String, DataScopeAssignment> dataScopes) {
        AuthenticatedUser user = new AuthenticatedUser(1L, 1L, "operator", Set.of("ORG_ADMIN"),
            Boolean.FALSE, "admin", null, null, null, dataScopes, null, null);
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }
}
