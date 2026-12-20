package com.cornerstone.module.education;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.auth.scope.DataScopeAssignment;
import com.cornerstone.core.auth.scope.DataScopeContext;
import com.cornerstone.core.auth.scope.DataScopeLevel;
import com.cornerstone.module.education.domain.entity.ClassTeacherEntity;
import com.cornerstone.module.education.domain.entity.TeacherEntity;
import com.cornerstone.module.education.domain.entity.TeachingClassEntity;
import com.cornerstone.module.education.mapper.ClassTeacherMapper;
import com.cornerstone.module.education.mapper.TeacherMapper;
import com.cornerstone.module.education.mapper.TeachingClassMapper;
import com.cornerstone.module.education.support.ClassRoleDataScopeExpander;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ClassRoleDataScopeExpanderTest {

    private static final Long INSTITUTION_ID = 7L;
    private static final Long USER_ID = 11L;

    private final TeacherMapper teacherMapper = mock(TeacherMapper.class);
    private final ClassTeacherMapper classTeacherMapper = mock(ClassTeacherMapper.class);
    private final TeachingClassMapper classMapper = mock(TeachingClassMapper.class);
    private final ClassRoleDataScopeExpander expander =
        new ClassRoleDataScopeExpander(teacherMapper, classTeacherMapper, classMapper);

    @Test
    void nonRelatedLevelIsReturnedUnchanged() {
        DataScopeAssignment custom = new DataScopeAssignment(DataScopeLevel.CUSTOM, Set.of(101L));

        assertSame(custom, expander.expand(context(), custom));
        verify(teacherMapper, never()).selectList(any(LambdaQueryWrapper.class));
    }

    @Test
    void expandsActiveRelationsOfAllTeacherRolesAndFiltersLeftOrDeletedClasses() {
        TeacherEntity teacher = new TeacherEntity();
        teacher.setId(21L);
        when(teacherMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(teacher));
        // 主讲、助教、代课都算；已离开的不算（SQL 层已过滤 status，这里模拟查出的有效行）
        ClassTeacherEntity lead = relation(101L);
        ClassTeacherEntity assistant = relation(102L);
        ClassTeacherEntity substitute = relation(103L);
        when(classTeacherMapper.selectList(any(LambdaQueryWrapper.class)))
            .thenReturn(List.of(lead, assistant, substitute));
        TeachingClassEntity existing1 = new TeachingClassEntity();
        existing1.setId(101L);
        TeachingClassEntity existing2 = new TeachingClassEntity();
        existing2.setId(102L);
        // 103 已删除，查询不到，不应进入白名单
        when(classMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(existing1, existing2));

        DataScopeAssignment result = expander.expand(context(),
            new DataScopeAssignment(DataScopeLevel.RELATED, Set.of()));

        assertEquals(DataScopeLevel.CUSTOM, result.level());
        assertEquals(Set.of(101L, 102L), result.values());
    }

    @Test
    void customValuesFromOtherRolesAreUnionedIntoExpandedSet() {
        TeacherEntity teacher = new TeacherEntity();
        teacher.setId(21L);
        when(teacherMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(teacher));
        when(classTeacherMapper.selectList(any(LambdaQueryWrapper.class)))
            .thenReturn(List.of(relation(101L)));
        TeachingClassEntity existing = new TeachingClassEntity();
        existing.setId(101L);
        when(classMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(existing));

        DataScopeAssignment result = expander.expand(context(),
            new DataScopeAssignment(DataScopeLevel.RELATED, Set.of(202L)));

        assertEquals(DataScopeLevel.CUSTOM, result.level());
        assertEquals(Set.of(101L, 202L), result.values());
    }

    @Test
    void relationsWithLeftDateInThePastAreExcluded() {
        TeacherEntity teacher = new TeacherEntity();
        teacher.setId(21L);
        when(teacherMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(teacher));
        ClassTeacherEntity left = relation(101L);
        left.setLeftAt(LocalDate.now().minusDays(1));
        ClassTeacherEntity todayLeaving = relation(102L);
        todayLeaving.setLeftAt(LocalDate.now());
        ClassTeacherEntity notLeft = relation(103L);
        notLeft.setLeftAt(null);
        when(classTeacherMapper.selectList(any(LambdaQueryWrapper.class)))
            .thenReturn(List.of(left, todayLeaving, notLeft));
        TeachingClassEntity existing = new TeachingClassEntity();
        existing.setId(102L);
        TeachingClassEntity existing2 = new TeachingClassEntity();
        existing2.setId(103L);
        when(classMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(existing, existing2));

        DataScopeAssignment result = expander.expand(context(),
            new DataScopeAssignment(DataScopeLevel.RELATED, Set.of()));

        // 昨天已离开的不算；今天到期仍算；left_at 为空算在任
        assertEquals(Set.of(102L, 103L), result.values());
    }

    @Test
    void noTeacherProfileFailsClosedWithEmptySet() {
        when(teacherMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of());

        DataScopeAssignment result = expander.expand(context(),
            new DataScopeAssignment(DataScopeLevel.RELATED, Set.of()));

        assertEquals(DataScopeLevel.CUSTOM, result.level());
        assertEquals(Set.of(), result.values());
    }

    @Test
    void noActiveRelationFailsClosedWithEmptySet() {
        TeacherEntity teacher = new TeacherEntity();
        teacher.setId(21L);
        when(teacherMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(teacher));
        when(classTeacherMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of());

        DataScopeAssignment result = expander.expand(context(),
            new DataScopeAssignment(DataScopeLevel.RELATED, Set.of()));

        assertEquals(DataScopeLevel.CUSTOM, result.level());
        assertEquals(Set.of(), result.values());
    }

    private static DataScopeContext context() {
        return new DataScopeContext(USER_ID, INSTITUTION_ID, null, List.of(3L));
    }

    private static ClassTeacherEntity relation(Long classId) {
        ClassTeacherEntity entity = new ClassTeacherEntity();
        entity.setInstitutionId(INSTITUTION_ID);
        entity.setClassId(classId);
        entity.setTeacherId(21L);
        entity.setStatus("active");
        entity.setLeftAt(LocalDate.now().plusDays(30));
        return entity;
    }
}
