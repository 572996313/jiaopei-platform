package com.cornerstone.module.organization;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.auth.scope.DataScopeApplier;
import com.cornerstone.core.auth.scope.DataScopeAssignment;
import com.cornerstone.core.auth.scope.DataScopeBinding;
import com.cornerstone.core.auth.scope.DataScopeColumnMode;
import com.cornerstone.core.auth.scope.DataScopeLevel;
import com.cornerstone.core.auth.scope.DataScopeResource;
import com.cornerstone.core.auth.scope.DataScopeResourceContributor;
import com.cornerstone.core.auth.scope.DataScopeResourceRegistry;
import com.cornerstone.module.organization.domain.entity.CampusEntity;
import com.cornerstone.module.organization.service.support.CampusDataScopeDimensionApplier;
import com.cornerstone.module.organization.service.support.OrganizationDataScopeResourceContributor;
import com.cornerstone.core.tenant.service.support.OrgDataScopeDimensionApplier;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrganizationDataScopeResourceTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void registryMergesContributorsAndRejectsDuplicateResource() {
        DataScopeResourceRegistry registry = new DataScopeResourceRegistry(
            List.of(new OrganizationDataScopeResourceContributor()));

        DataScopeResource campus = registry.require(OrganizationDataScopeResourceContributor.CAMPUS);
        assertTrue(campus.bindings().stream()
            .anyMatch(binding -> "CAMPUS".equals(binding.dimensionKey())
                && "id".equals(binding.column())
                && binding.mode() == DataScopeColumnMode.DIRECT));
        assertTrue(campus.bindings().stream()
            .anyMatch(binding -> "ORG".equals(binding.dimensionKey())
                && "institution_id".equals(binding.column())));

        DataScopeResourceContributor duplicate = () -> List.of(new DataScopeResource(
            OrganizationDataScopeResourceContributor.CAMPUS, "重复校区",
            List.of(new DataScopeBinding("CAMPUS", "id", DataScopeColumnMode.DIRECT))));
        assertThrows(IllegalStateException.class, () -> new DataScopeResourceRegistry(
            List.of(new OrganizationDataScopeResourceContributor(), duplicate)));
    }

    @Test
    void explicitApplierBuildsCampusAndOrgConditions() {
        authenticate(new DataScopeAssignment(DataScopeLevel.CUSTOM, Set.of(11L, 12L)));
        DataScopeApplier applier = applier();

        QueryWrapper<CampusEntity> wrapper = new QueryWrapper<>();
        applier.apply(wrapper, OrganizationDataScopeResourceContributor.CAMPUS);

        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("id IN"), sql);
        assertTrue(sql.contains("institution_id ="), sql);
        assertTrue(wrapper.getParamNameValuePairs().containsValue(11L), sql);
        assertTrue(wrapper.getParamNameValuePairs().containsValue(12L), sql);
        assertTrue(wrapper.getParamNameValuePairs().containsValue(9L), sql);
    }

    @Test
    void emptyCampusWhitelistStillFailsClosed() {
        authenticate(new DataScopeAssignment(DataScopeLevel.CUSTOM, Set.of()));
        DataScopeApplier applier = applier();

        QueryWrapper<CampusEntity> wrapper = new QueryWrapper<>();
        applier.apply(wrapper, OrganizationDataScopeResourceContributor.CAMPUS);

        assertTrue(wrapper.getSqlSegment().replace(" ", "").contains("1=0"), wrapper.getSqlSegment());
    }

    @Test
    void nullableCampusBindingKeepsInstitutionWideRowsVisible() {
        authenticate(new DataScopeAssignment(DataScopeLevel.CUSTOM, Set.of(11L)));
        DataScopeApplier applier = applier();

        QueryWrapper<CampusEntity> wrapper = new QueryWrapper<>();
        applier.apply(wrapper, OrganizationDataScopeResourceContributor.TIME_SLOT_TEMPLATE);

        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("campus_id IS NULL"), sql);
        assertTrue(sql.contains("campus_id IN"), sql);
    }

    @Test
    void missingResourceOrDimensionApplierFailsFast() {
        DataScopeResourceRegistry registry = new DataScopeResourceRegistry(
            List.of(new OrganizationDataScopeResourceContributor()));
        DataScopeApplier withoutAppliers = new DataScopeApplier(registry, List.of());

        QueryWrapper<CampusEntity> wrapper = new QueryWrapper<>();
        assertThrows(IllegalStateException.class,
            () -> withoutAppliers.apply(wrapper, OrganizationDataScopeResourceContributor.CAMPUS));
        assertThrows(IllegalStateException.class,
            () -> withoutAppliers.apply(wrapper, "jp_missing_table"));
    }

    private DataScopeApplier applier() {
        DataScopeResourceRegistry registry = new DataScopeResourceRegistry(
            List.of(new OrganizationDataScopeResourceContributor()));
        return new DataScopeApplier(registry, List.of(
            new OrgDataScopeDimensionApplier(),
            new CampusDataScopeDimensionApplier()));
    }

    private void authenticate(DataScopeAssignment campusAssignment) {
        AuthenticatedUser user = new AuthenticatedUser(1L, 9L, "operator", Set.of(), Set.of(),
            Boolean.FALSE, "admin", null, null, null,
            Map.of("CAMPUS", campusAssignment));
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }
}
