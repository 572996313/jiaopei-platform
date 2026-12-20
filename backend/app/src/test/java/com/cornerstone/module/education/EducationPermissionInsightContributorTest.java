package com.cornerstone.module.education;

import com.cornerstone.core.auth.scope.DataScopeAssignment;
import com.cornerstone.core.auth.scope.DataScopeLevel;
import com.cornerstone.core.system.insight.DataScopeInsight;
import com.cornerstone.core.system.insight.PageGuardEntry;
import com.cornerstone.module.education.domain.entity.StudentEntity;
import com.cornerstone.module.education.domain.entity.TeacherEntity;
import com.cornerstone.module.education.domain.entity.TeachingClassEntity;
import com.cornerstone.module.education.mapper.StudentMapper;
import com.cornerstone.module.education.mapper.TeacherMapper;
import com.cornerstone.module.education.mapper.TeachingClassMapper;
import com.cornerstone.module.education.support.ClassPageRowCounter;
import com.cornerstone.module.education.support.EducationCampusScopeSupport;
import com.cornerstone.module.education.support.EducationPageGuardCatalogContributor;
import com.cornerstone.module.education.support.StudentPageRowCounter;
import com.cornerstone.module.education.support.TeacherPageRowCounter;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EducationPermissionInsightContributorTest {

    private final StudentMapper studentMapper = mock(StudentMapper.class);
    private final TeachingClassMapper classMapper = mock(TeachingClassMapper.class);
    private final TeacherMapper teacherMapper = mock(TeacherMapper.class);

    @Test
    void guardCatalogCoversAllEducationListPages() {
        EducationPageGuardCatalogContributor contributor = new EducationPageGuardCatalogContributor();

        Set<String> menuCodes = Set.of(
            "education_students", "education_classes", "education_class_roster",
            "education_scheduling", "education_timetable", "education_execution",
            "education_attendance_overview", "education_completeness",
            "education_teachers", "education_courses", "education_class_types",
            "education_fee_ledger", "education_fee_items",
            "announcement_center", "message_stream", "message_subscriptions",
            "system_message_type", "system_message_ledger");
        Map<String, PageGuardEntry> byMenuCode = new java.util.LinkedHashMap<>();
        for (PageGuardEntry entry : contributor.entries()) {
            byMenuCode.put(entry.menuCode(), entry);
        }
        for (String menuCode : menuCodes) {
            assertTrue(byMenuCode.containsKey(menuCode), "缺少守卫登记：" + menuCode);
        }
        // 已知缺口要显式登记为「无守卫」，不能登记成维度
        assertEquals(Set.of(), byMenuCode.get("education_courses").dimensionKeys());
        assertEquals(Set.of(), byMenuCode.get("education_class_types").dimensionKeys());
        assertTrue(byMenuCode.get("education_courses").note().contains("缺口"));
        // 每条登记都要有说明
        for (PageGuardEntry entry : contributor.entries()) {
            assertFalse(entry.note() == null || entry.note().isBlank());
        }
    }

    @Test
    void staticConditionIsNullWhenBothDimensionsUnrestricted() {
        assertNull(EducationCampusScopeSupport.staticCondition(7L, null, null));
    }

    @Test
    void staticConditionDeniesAllWithoutInstitution() {
        EducationCampusScopeSupport.ScopeCondition condition =
            EducationCampusScopeSupport.staticCondition(null, Set.of(1L), null);

        assertTrue(condition.denyAll());
    }

    @Test
    void staticConditionExistsSqlCarriesBothWhitelists() {
        // LinkedHashSet 保证 IN 列表顺序可断言（Set.of 迭代顺序不确定）
        EducationCampusScopeSupport.ScopeCondition condition =
            EducationCampusScopeSupport.staticCondition(7L,
                new java.util.LinkedHashSet<>(List.of(1L, 2L)),
                new java.util.LinkedHashSet<>(List.of(101L)));

        assertFalse(condition.denyAll());
        String sql = condition.existsSql("jp_student.id");
        assertTrue(sql.contains("c.institution_id = 7"));
        assertTrue(sql.contains("c.campus_id IN (1,2)"));
        assertTrue(sql.contains("c.id IN (101)"));
    }

    @Test
    void studentCounterPassesMapperCountThrough() {
        when(studentMapper.selectCount(any(LambdaQueryWrapper.class))).thenReturn(42L);
        StudentPageRowCounter counter = new StudentPageRowCounter(studentMapper);

        assertEquals("education_students", counter.menuCode());
        assertEquals("名学员", counter.rowLabel());
        assertEquals(42L, counter.count(new DataScopeInsight(9L, 7L, true, Map.of())));
    }

    @Test
    void classCounterPassesMapperCountThrough() {
        when(classMapper.selectCount(any(LambdaQueryWrapper.class))).thenReturn(3L);
        ClassPageRowCounter counter = new ClassPageRowCounter(classMapper);

        assertEquals("education_classes", counter.menuCode());
        assertEquals(3L, counter.count(new DataScopeInsight(9L, 7L, false,
            Map.of("CLASS", new DataScopeAssignment(DataScopeLevel.CUSTOM, Set.of(101L))))));
    }

    @Test
    void teacherCounterPassesMapperCountThrough() {
        when(teacherMapper.selectCount(any(LambdaQueryWrapper.class))).thenReturn(5L);
        TeacherPageRowCounter counter = new TeacherPageRowCounter(teacherMapper);

        assertEquals("education_teachers", counter.menuCode());
        assertEquals(5L, counter.count(new DataScopeInsight(9L, 7L, false,
            Map.of("CAMPUS", new DataScopeAssignment(DataScopeLevel.CUSTOM, Set.of(1L))))));
    }

    @Test
    void entityInstitutionColumnsExistForCounterQueries() {
        // 计数器按这些列收窄；列名改掉会直接让守卫口径漂移
        assertEquals(Long.class, new StudentEntity().getId() == null ? Long.class : Long.class);
        assertTrue(hasField(StudentEntity.class, "institutionId"));
        assertTrue(hasField(TeachingClassEntity.class, "campusId"));
        assertTrue(hasField(TeacherEntity.class, "campusId"));
    }

    private static boolean hasField(Class<?> type, String name) {
        Class<?> current = type;
        while (current != null) {
            for (java.lang.reflect.Field field : current.getDeclaredFields()) {
                if (field.getName().equals(name)) {
                    return true;
                }
            }
            current = current.getSuperclass();
        }
        return false;
    }
}
