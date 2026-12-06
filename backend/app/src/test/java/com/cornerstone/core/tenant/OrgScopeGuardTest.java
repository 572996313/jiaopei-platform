package com.cornerstone.core.tenant;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.auth.domain.UserAccountEntity;
import com.cornerstone.core.auth.scope.DataScopeAssignment;
import com.cornerstone.core.auth.scope.DataScopeLevel;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.tenant.service.support.OrgScopeGuard;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrgScopeGuardTest {

    /** 单独跑本测试时没有 Spring 上下文，lambda 列名缓存要手动初始化，否则 getSqlSegment() 直接抛错 */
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
    void unconfiguredPinsToOwnInstitutionInsteadOfOpeningUp() {
        // 未配置不能等于"不过滤"：底座用户列表没有别处的机构收口，少一个条件就是跨租户读全表
        authenticate(1L, 9L, Set.of("ORG_ADMIN"), null);

        LambdaQueryWrapper<UserAccountEntity> wrapper = new LambdaQueryWrapper<>();
        OrgScopeGuard.apply(wrapper, UserAccountEntity::getInstitutionId);

        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("institution_id ="), sql);
        assertTrue(wrapper.getParamNameValuePairs().containsValue(9L), sql);
    }

    @Test
    void allLevelAlsoPinsToOwnInstitution() {
        authenticate(1L, 9L, Set.of("ORG_ADMIN"),
            new DataScopeAssignment(DataScopeLevel.ALL, Set.of()));

        LambdaQueryWrapper<UserAccountEntity> wrapper = new LambdaQueryWrapper<>();
        OrgScopeGuard.apply(wrapper, UserAccountEntity::getInstitutionId);

        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("institution_id ="), sql);
        assertTrue(wrapper.getParamNameValuePairs().containsValue(9L), sql);
    }

    @Test
    void orgAndBelowExpandsSubtreeByPathSubquery() {
        authenticate(1L, 9L, Set.of("ORG_ADMIN"),
            new DataScopeAssignment(DataScopeLevel.ORG_AND_BELOW, Set.of()));

        LambdaQueryWrapper<UserAccountEntity> wrapper = new LambdaQueryWrapper<>();
        OrgScopeGuard.apply(wrapper, UserAccountEntity::getInstitutionId);

        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("org_path LIKE"), sql);
        assertTrue(sql.contains("sys_institution"), sql);
        assertTrue(sql.contains("NULLIF"), sql);
    }

    @Test
    void customWhitelistIsUsedAsIs() {
        authenticate(1L, 9L, Set.of("ORG_ADMIN"),
            new DataScopeAssignment(DataScopeLevel.CUSTOM, Set.of(11L, 12L)));

        LambdaQueryWrapper<UserAccountEntity> wrapper = new LambdaQueryWrapper<>();
        OrgScopeGuard.apply(wrapper, UserAccountEntity::getInstitutionId);

        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("institution_id IN"), sql);
        assertTrue(wrapper.getParamNameValuePairs().containsValue(11L), sql);
        assertTrue(wrapper.getParamNameValuePairs().containsValue(12L), sql);
    }

    @Test
    void emptyCustomWhitelistFailsClosed() {
        // 删光授权后必须一条都看不到，不能退化成"没配置 = 全部"
        authenticate(1L, 9L, Set.of("ORG_ADMIN"),
            new DataScopeAssignment(DataScopeLevel.CUSTOM, Set.of()));

        LambdaQueryWrapper<UserAccountEntity> wrapper = new LambdaQueryWrapper<>();
        OrgScopeGuard.apply(wrapper, UserAccountEntity::getInstitutionId);

        assertTrue(wrapper.getSqlSegment().replace(" ", "").contains("1=0"), wrapper.getSqlSegment());
    }

    @Test
    void orgAndBelowUnionsCustomWhitelistOnTopOfSubtree() {
        authenticate(1L, 9L, Set.of("ORG_ADMIN"),
            new DataScopeAssignment(DataScopeLevel.ORG_AND_BELOW, Set.of(77L)));

        LambdaQueryWrapper<UserAccountEntity> wrapper = new LambdaQueryWrapper<>();
        OrgScopeGuard.apply(wrapper, UserAccountEntity::getInstitutionId);

        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("org_path LIKE"), sql);
        assertTrue(sql.contains("institution_id IN"), sql);
        assertTrue(sql.contains("OR"), sql);
    }

    @Test
    void missingOwnInstitutionFailsClosed() {
        // 账号没挂机构时不能放开整表
        authenticate(1L, null, Set.of("ORG_ADMIN"),
            new DataScopeAssignment(DataScopeLevel.ORG_AND_BELOW, Set.of()));

        LambdaQueryWrapper<UserAccountEntity> wrapper = new LambdaQueryWrapper<>();
        OrgScopeGuard.apply(wrapper, UserAccountEntity::getInstitutionId);

        assertTrue(wrapper.getSqlSegment().replace(" ", "").contains("1=0"), wrapper.getSqlSegment());
    }

    @Test
    void platformAdminStaysUnrestricted() {
        authenticate(1L, 9L, Set.of("PLATFORM_ADMIN"),
            new DataScopeAssignment(DataScopeLevel.SELF, Set.of()));

        LambdaQueryWrapper<UserAccountEntity> wrapper = new LambdaQueryWrapper<>();
        OrgScopeGuard.apply(wrapper, UserAccountEntity::getInstitutionId);

        assertTrue(wrapper.getSqlSegment().isEmpty(), wrapper.getSqlSegment());
    }

    @Test
    void noAuthenticationStaysUnrestrictedForUnitTests() {
        LambdaQueryWrapper<UserAccountEntity> wrapper = new LambdaQueryWrapper<>();
        OrgScopeGuard.apply(wrapper, UserAccountEntity::getInstitutionId);

        assertTrue(wrapper.getSqlSegment().isEmpty(), wrapper.getSqlSegment());
    }

    @Test
    void stringColumnOverloadUsesSameRules() {
        // 注解驱动的 QueryDefinition 走 QueryWrapper + 列名，口径必须与 Lambda 版一致
        authenticate(1L, 9L, Set.of("ORG_ADMIN"),
            new DataScopeAssignment(DataScopeLevel.CUSTOM, Set.of(11L)));

        QueryWrapper<UserAccountEntity> wrapper = new QueryWrapper<>();
        OrgScopeGuard.apply(wrapper, "institution_id");

        assertTrue(wrapper.getSqlSegment().contains("institution_id IN"), wrapper.getSqlSegment());
    }

    @Test
    void filterOnOwnInstitutionIsAllowed() {
        authenticate(1L, 9L, Set.of("ORG_ADMIN"), null);
        assertDoesNotThrow(() -> OrgScopeGuard.assertFilterable(9L, "用户"));
    }

    @Test
    void filterOnWhitelistedInstitutionIsAllowed() {
        authenticate(1L, 9L, Set.of("ORG_ADMIN"),
            new DataScopeAssignment(DataScopeLevel.CUSTOM, Set.of(11L)));
        assertDoesNotThrow(() -> OrgScopeGuard.assertFilterable(11L, "用户"));
    }

    @Test
    void filterOnOtherInstitutionIsForbidden() {
        authenticate(1L, 9L, Set.of("ORG_ADMIN"),
            new DataScopeAssignment(DataScopeLevel.CUSTOM, Set.of(11L)));

        assertThrows(BusinessException.class, () -> OrgScopeGuard.assertFilterable(99L, "用户"));
    }

    @Test
    void orgAndBelowFilterIsNotBlockedUpFront() {
        // 子树范围要查库才知道，这里放行后由查询条件求交，筛子树外的机构只会得到空结果
        authenticate(1L, 9L, Set.of("ORG_ADMIN"),
            new DataScopeAssignment(DataScopeLevel.ORG_AND_BELOW, Set.of()));

        assertDoesNotThrow(() -> OrgScopeGuard.assertFilterable(99L, "用户"));
    }

    @Test
    void platformAdminCanFilterAnyInstitution() {
        authenticate(1L, 9L, Set.of("PLATFORM_ADMIN"), null);
        assertDoesNotThrow(() -> OrgScopeGuard.assertFilterable(99L, "用户"));
    }

    @Test
    void levelDefaultsToAllWhenUnconfigured() {
        authenticate(1L, 9L, Set.of("ORG_ADMIN"), null);
        assertTrue(DataScopeLevel.ALL.equals(OrgScopeGuard.level()));
        assertFalse(DataScopeLevel.CUSTOM.equals(OrgScopeGuard.level()));
    }

    private void authenticate(Long userId, Long orgId, Set<String> roles, DataScopeAssignment assignment) {
        Map<String, DataScopeAssignment> dataScopes =
            assignment == null ? null : Map.of(OrgScopeGuard.DIMENSION_KEY, assignment);
        AuthenticatedUser user = new AuthenticatedUser(userId, orgId, "operator", roles, Set.of(),
            Boolean.FALSE, "admin", null, null, null, dataScopes);
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }
}
