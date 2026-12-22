package com.cornerstone.core.auth.scope;

import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.config.properties.CornerstoneProperties;
import com.cornerstone.core.tenant.service.support.OrgDataScopeDimensionApplier;
import com.cornerstone.module.organization.service.support.CampusDataScopeDimensionApplier;
import com.cornerstone.module.organization.service.support.OrganizationDataScopeResourceContributor;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.schema.Table;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DataScopePermissionHandlerTest {

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
        DataScopeContextHolder.clear();
    }

    @Test
    void shadowModeDoesNotModifySql() {
        authenticate();
        DataScopeContextHolder.set(autoContext("jp_campus"));
        DataScopePermissionHandler handler = handler(DataScopeRuntimeMode.SHADOW);

        Expression expression = handler.getSqlSegment(new Table("jp_campus"), null, "CampusMapper.selectList");

        assertNull(expression);
    }

    @Test
    void enforceModeAppendsCampusAndOrgConditions() {
        authenticate();
        DataScopeContextHolder.set(autoContext("jp_campus"));
        DataScopePermissionHandler handler = handler(DataScopeRuntimeMode.ENFORCE);

        Expression expression = handler.getSqlSegment(new Table("jp_campus"), null, "CampusMapper.selectList");

        assertNotNull(expression);
        String sql = expression.toString();
        assertTrue(sql.contains("id IN (11, 12)"), sql);
        assertTrue(sql.contains("institution_id = 9"), sql);
    }

    @Test
    void enforceModeQualifiesColumnWithTableAlias() {
        authenticate();
        DataScopeContextHolder.set(autoContext("jp_campus"));
        DataScopePermissionHandler handler = handler(DataScopeRuntimeMode.ENFORCE);
        Table table = new Table("jp_campus");
        table.setAlias(new net.sf.jsqlparser.expression.Alias("c", false));

        Expression expression = handler.getSqlSegment(table, null, "CampusMapper.selectList");

        assertNotNull(expression);
        assertTrue(expression.toString().contains("c.id IN"), expression.toString());
    }

    @Test
    void offModeAndExplicitModeDoNotModifySql() {
        authenticate();
        DataScopeContextHolder.set(autoContext("jp_campus"));
        DataScopePermissionHandler off = handler(DataScopeRuntimeMode.OFF);
        assertNull(off.getSqlSegment(new Table("jp_campus"), null, "CampusMapper.selectList"));

        DataScopeContextHolder.set(new DataScopeRequestContext(
            "SampleController#list()", Set.of("jp_campus"), DataScopeMode.EXPLICIT));
        DataScopePermissionHandler enforce = handler(DataScopeRuntimeMode.ENFORCE);
        assertNull(enforce.getSqlSegment(new Table("jp_campus"), null, "CampusMapper.selectList"));
    }

    @Test
    void unrestrictedUserInEnforceModeReturnsNull() {
        AuthenticatedUser platformAdmin = new AuthenticatedUser(1L, 9L, "admin", Set.of("PLATFORM_ADMIN"),
            Set.of(), Boolean.FALSE, "admin");
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(platformAdmin, null, List.of()));
        DataScopeContextHolder.set(autoContext("jp_campus"));
        DataScopePermissionHandler handler = handler(DataScopeRuntimeMode.ENFORCE);

        assertNull(handler.getSqlSegment(new Table("jp_campus"), null, "CampusMapper.selectList"));
    }

    @Test
    void unrelatedTableIsNotTouched() {
        authenticate();
        DataScopeContextHolder.set(autoContext("jp_campus"));
        DataScopePermissionHandler handler = handler(DataScopeRuntimeMode.ENFORCE);

        assertNull(handler.getSqlSegment(new Table("sys_user_account"), null, "UserMapper.selectList"));
    }

    private DataScopePermissionHandler handler(DataScopeRuntimeMode mode) {
        DataScopeResourceRegistry registry = new DataScopeResourceRegistry(
            List.of(new OrganizationDataScopeResourceContributor()));
        DataScopeApplier applier = new DataScopeApplier(registry, List.of(
            new OrgDataScopeDimensionApplier(),
            new CampusDataScopeDimensionApplier()));
        CornerstoneProperties properties = new CornerstoneProperties();
        properties.getDataScope().setMode(mode);
        return new DataScopePermissionHandler(applier, properties);
    }

    private DataScopeRequestContext autoContext(String resource) {
        return new DataScopeRequestContext("SampleController#list()", Set.of(resource), DataScopeMode.AUTO);
    }

    private void authenticate() {
        AuthenticatedUser user = new AuthenticatedUser(1L, 9L, "operator", Set.of(), Set.of(),
            Boolean.FALSE, "admin", null, null, null,
            Map.of("CAMPUS", new DataScopeAssignment(
                DataScopeLevel.CUSTOM, Set.of(11L, 12L))));
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }
}
