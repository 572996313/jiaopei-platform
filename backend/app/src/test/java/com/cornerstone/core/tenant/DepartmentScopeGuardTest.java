package com.cornerstone.core.tenant;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.auth.domain.UserAccountEntity;
import com.cornerstone.core.auth.scope.DataScopeAssignment;
import com.cornerstone.core.auth.scope.DataScopeLevel;
import com.cornerstone.core.tenant.service.support.DepartmentScopeGuard;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

class DepartmentScopeGuardTest {

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
            UserAccountEntity.class);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void unconfiguredPinsToOwnInstitution() {
        authenticate(1L, 9L, 30L, null);

        LambdaQueryWrapper<UserAccountEntity> wrapper = new LambdaQueryWrapper<>();
        apply(wrapper);

        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("institution_id ="), sql);
        assertTrue(wrapper.getParamNameValuePairs().containsValue(9L), sql);
    }

    @Test
    void allLevelPinsToOwnInstitution() {
        authenticate(1L, 9L, 30L, new DataScopeAssignment(DataScopeLevel.ALL, Set.of()));

        LambdaQueryWrapper<UserAccountEntity> wrapper = new LambdaQueryWrapper<>();
        apply(wrapper);

        // 参数表在 getSqlSegment() 时才惰性填充，必须先取 SQL 再查参数
        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("institution_id ="), sql);
        assertTrue(wrapper.getParamNameValuePairs().containsValue(9L), sql);
    }

    @Test
    void orgAndBelowExpandsInstitutionSubtree() {
        authenticate(1L, 9L, 30L, new DataScopeAssignment(DataScopeLevel.ORG_AND_BELOW, Set.of()));

        LambdaQueryWrapper<UserAccountEntity> wrapper = new LambdaQueryWrapper<>();
        apply(wrapper);

        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("org_path LIKE"), sql);
        assertTrue(sql.contains("NULLIF"), sql);
    }

    @Test
    void departmentLevelAnchorsOnOwnDepartment() {
        authenticate(1L, 9L, 30L, new DataScopeAssignment(DataScopeLevel.DEPT, Set.of()));

        LambdaQueryWrapper<UserAccountEntity> wrapper = new LambdaQueryWrapper<>();
        apply(wrapper);

        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("department_id ="), sql);
        assertTrue(wrapper.getParamNameValuePairs().containsValue(30L), sql);
    }

    @Test
    void departmentAndBelowExpandsDepartmentSubtree() {
        authenticate(1L, 9L, 30L, new DataScopeAssignment(DataScopeLevel.DEPT_AND_BELOW, Set.of()));

        LambdaQueryWrapper<UserAccountEntity> wrapper = new LambdaQueryWrapper<>();
        apply(wrapper);

        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("dept_path LIKE"), sql);
        assertTrue(sql.contains("sys_department"), sql);
    }

    @Test
    void selfLevelAnchorsOnOwnAccount() {
        authenticate(1L, 9L, 30L, new DataScopeAssignment(DataScopeLevel.SELF, Set.of()));

        LambdaQueryWrapper<UserAccountEntity> wrapper = new LambdaQueryWrapper<>();
        apply(wrapper);

        String sql = wrapper.getSqlSegment();
        // 用户列表的归属人列就是账号主键
        assertTrue(sql.contains("id ="), sql);
        assertTrue(wrapper.getParamNameValuePairs().containsValue(1L), sql);
    }

    @Test
    void customWhitelistNarrowsToSelectedDepartments() {
        authenticate(1L, 9L, 30L, new DataScopeAssignment(DataScopeLevel.CUSTOM, Set.of(31L, 32L)));

        LambdaQueryWrapper<UserAccountEntity> wrapper = new LambdaQueryWrapper<>();
        apply(wrapper);

        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("department_id IN"), sql);
        assertTrue(wrapper.getParamNameValuePairs().containsValue(31L), sql);
        assertTrue(wrapper.getParamNameValuePairs().containsValue(32L), sql);
    }

    @Test
    void emptyCustomWhitelistFailsClosed() {
        authenticate(1L, 9L, 30L, new DataScopeAssignment(DataScopeLevel.CUSTOM, Set.of()));

        LambdaQueryWrapper<UserAccountEntity> wrapper = new LambdaQueryWrapper<>();
        apply(wrapper);

        assertTrue(wrapper.getSqlSegment().replace(" ", "").contains("1=0"), wrapper.getSqlSegment());
    }

    @Test
    void missingDepartmentFailsClosed() {
        // 部门级却没挂部门：不能退化成"看全机构"
        authenticate(1L, 9L, null, new DataScopeAssignment(DataScopeLevel.DEPT, Set.of()));

        LambdaQueryWrapper<UserAccountEntity> wrapper = new LambdaQueryWrapper<>();
        apply(wrapper);

        assertTrue(wrapper.getSqlSegment().replace(" ", "").contains("1=0"), wrapper.getSqlSegment());
    }

    @Test
    void missingDepartmentForSubtreeFailsClosed() {
        authenticate(1L, 9L, null, new DataScopeAssignment(DataScopeLevel.DEPT_AND_BELOW, Set.of()));

        LambdaQueryWrapper<UserAccountEntity> wrapper = new LambdaQueryWrapper<>();
        apply(wrapper);

        assertTrue(wrapper.getSqlSegment().replace(" ", "").contains("1=0"), wrapper.getSqlSegment());
    }

    @Test
    void missingOwnInstitutionFailsClosed() {
        authenticate(1L, null, 30L, new DataScopeAssignment(DataScopeLevel.ALL, Set.of()));

        LambdaQueryWrapper<UserAccountEntity> wrapper = new LambdaQueryWrapper<>();
        apply(wrapper);

        assertTrue(wrapper.getSqlSegment().replace(" ", "").contains("1=0"), wrapper.getSqlSegment());
    }

    @Test
    void platformAdminStaysUnrestricted() {
        authenticate(1L, 9L, 30L, new DataScopeAssignment(DataScopeLevel.SELF, Set.of()), "PLATFORM_ADMIN");

        LambdaQueryWrapper<UserAccountEntity> wrapper = new LambdaQueryWrapper<>();
        apply(wrapper);

        assertTrue(wrapper.getSqlSegment().isEmpty(), wrapper.getSqlSegment());
    }

    @Test
    void noAuthenticationStaysUnrestrictedForUnitTests() {
        LambdaQueryWrapper<UserAccountEntity> wrapper = new LambdaQueryWrapper<>();
        apply(wrapper);

        assertTrue(wrapper.getSqlSegment().isEmpty(), wrapper.getSqlSegment());
    }

    @Test
    void stringColumnOverloadUsesSameRules() {
        authenticate(1L, 9L, 30L, new DataScopeAssignment(DataScopeLevel.DEPT, Set.of()));

        QueryWrapper<UserAccountEntity> wrapper = new QueryWrapper<>();
        DepartmentScopeGuard.apply(wrapper, "institution_id", "department_id", "id");

        assertTrue(wrapper.getSqlSegment().contains("department_id ="), wrapper.getSqlSegment());
    }

    @Test
    void assignmentReportsSnapshotValue() {
        DataScopeAssignment assignment = new DataScopeAssignment(DataScopeLevel.DEPT, Set.of());
        authenticate(1L, 9L, 30L, assignment);

        assertEquals(assignment, DepartmentScopeGuard.assignment());
        assertEquals(DataScopeLevel.DEPT, DepartmentScopeGuard.level());
    }

    private void apply(LambdaQueryWrapper<UserAccountEntity> wrapper) {
        DepartmentScopeGuard.apply(wrapper,
            UserAccountEntity::getInstitutionId,
            UserAccountEntity::getDepartmentId,
            UserAccountEntity::getId);
    }

    private void authenticate(Long userId, Long orgId, Long departmentId, DataScopeAssignment assignment) {
        authenticate(userId, orgId, departmentId, assignment, null);
    }

    private void authenticate(Long userId, Long orgId, Long departmentId, DataScopeAssignment assignment,
                              String role) {
        Set<String> roles = role == null ? Set.of("ORG_ADMIN") : Set.of(role);
        Map<String, DataScopeAssignment> dataScopes =
            assignment == null ? null : Map.of(DepartmentScopeGuard.DIMENSION_KEY, assignment);
        AuthenticatedUser user = new AuthenticatedUser(userId, orgId, "operator", roles, Set.of(),
            Boolean.FALSE, "admin", null, null, departmentId, dataScopes);
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }
}
