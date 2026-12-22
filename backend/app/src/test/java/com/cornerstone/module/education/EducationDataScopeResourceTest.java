package com.cornerstone.module.education;

import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.auth.scope.DataScopeApplier;
import com.cornerstone.core.auth.scope.DataScopeAssignment;
import com.cornerstone.core.auth.scope.DataScopeLevel;
import com.cornerstone.core.auth.scope.DataScopeResourceRegistry;
import com.cornerstone.core.tenant.service.support.OrgDataScopeDimensionApplier;
import com.cornerstone.module.education.support.ClassDataScopeDimensionApplier;
import com.cornerstone.module.education.support.EducationDataScopeResourceContributor;
import com.cornerstone.module.organization.service.support.CampusDataScopeDimensionApplier;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EducationDataScopeResourceTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void educationResourcesAreRegistered() {
        DataScopeResourceRegistry registry = new DataScopeResourceRegistry(
            List.of(new EducationDataScopeResourceContributor()));

        assertTrue(registry.find(EducationDataScopeResourceContributor.TEACHER).isPresent());
        assertTrue(registry.find(EducationDataScopeResourceContributor.TEACHING_CLASS).isPresent());
        assertTrue(registry.find(EducationDataScopeResourceContributor.FEE_PRICE).isPresent());
        assertTrue(registry.find(EducationDataScopeResourceContributor.FEE_LEDGER).isPresent());
        assertTrue(registry.find(EducationDataScopeResourceContributor.SCHOOL_CALENDAR_DAY).isPresent());
        assertTrue(registry.find(EducationDataScopeResourceContributor.SCHEDULE_PLAN).isPresent());
        assertTrue(registry.find(EducationDataScopeResourceContributor.SCHEDULE_LESSON).isPresent());
        assertTrue(registry.find(EducationDataScopeResourceContributor.SCHEDULE_AUTO_BATCH).isPresent());
        assertTrue(registry.find(EducationDataScopeResourceContributor.CLASS_CHANGE_NOTICE).isPresent());
    }

    @Test
    void teachingClassAppliesCampusClassAndOrgDimensions() {
        authenticate();
        DataScopeApplier applier = applier();

        List<String> conditions = applier.conditions(
            EducationDataScopeResourceContributor.TEACHING_CLASS, "c");

        assertTrue(conditions.contains("c.campus_id IN (11)"), conditions.toString());
        assertTrue(conditions.contains("c.id IN (21)"), conditions.toString());
        assertTrue(conditions.contains("c.institution_id IN (9)"), conditions.toString());
    }

    @Test
    void feePriceKeepsAllSentinelRowsForRestrictedRole() {
        authenticate();
        DataScopeApplier applier = applier();

        List<String> conditions = applier.conditions(
            EducationDataScopeResourceContributor.FEE_PRICE, "p");

        assertTrue(conditions.contains("(p.campus_id = 0 OR p.campus_id IN (11))"), conditions.toString());
        assertTrue(conditions.contains("(p.class_id = 0 OR p.class_id IN (21))"), conditions.toString());
    }

    private DataScopeApplier applier() {
        DataScopeResourceRegistry registry = new DataScopeResourceRegistry(
            List.of(new EducationDataScopeResourceContributor()));
        return new DataScopeApplier(registry, List.of(
            new OrgDataScopeDimensionApplier(),
            new CampusDataScopeDimensionApplier(),
            new ClassDataScopeDimensionApplier()));
    }

    private void authenticate() {
        AuthenticatedUser user = new AuthenticatedUser(1L, 5L, "operator", Set.of(), Set.of(),
            Boolean.FALSE, "admin", null, null, null,
            Map.of(
                "CAMPUS", new DataScopeAssignment(DataScopeLevel.CUSTOM, Set.of(11L)),
                "CLASS", new DataScopeAssignment(DataScopeLevel.CUSTOM, Set.of(21L)),
                "ORG", new DataScopeAssignment(DataScopeLevel.CUSTOM, Set.of(9L))));
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }
}
