package com.cornerstone.module.education.support;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.auth.scope.DataScopeAssignment;
import com.cornerstone.core.auth.scope.DataScopeContext;
import com.cornerstone.core.auth.scope.DataScopeLevel;
import com.cornerstone.core.auth.scope.RoleDataScopeAssignmentExpander;
import com.cornerstone.core.common.status.CommonStatus;
import com.cornerstone.module.education.domain.entity.ClassTeacherEntity;
import com.cornerstone.module.education.domain.entity.TeacherEntity;
import com.cornerstone.module.education.domain.entity.TeachingClassEntity;
import com.cornerstone.module.education.mapper.ClassTeacherMapper;
import com.cornerstone.module.education.mapper.TeacherMapper;
import com.cornerstone.module.education.mapper.TeachingClassMapper;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * 班级维度「本人任教班级」（RELATED）的请求期展开器。
 *
 * <p>这是全系统<b>唯一</b>维护「教师能看到哪些班级」业务关系的地方：</p>
 * <ol>
 *   <li>{@code jp_teacher.user_id} = 当前登录账号，且属于当前机构；</li>
 *   <li>{@code jp_class_teacher} 中该教师未删除、{@code status='active'}、且未离开
 *       （{@code left_at} 为空或 &gt;= 今天）的全部任课关系——主讲、助教、代课一视同仁；</li>
 *   <li>过滤到当前机构仍存在的班级（已删除的班级不进入白名单）。</li>
 * </ol>
 *
 * <p>故意不读排课关系（{@code jp_schedule_teacher_rel}）也不直接读 {@code jp_class.teacher_id}：
 * 前者口径不同、容易和任课关系打架，后者只是主讲关系的同步镜像。老师看不到某个班时，
 * 由业务员在班级任课里补一条关系即可，逻辑只有这一处。</p>
 *
 * <p>展开结果为空集时仍返回 {@code CUSTOM} 空集（失败方向收紧），不能退化成不限制。</p>
 */
@Component("classRoleDataScopeExpander")
public class ClassRoleDataScopeExpander implements RoleDataScopeAssignmentExpander {

    private final TeacherMapper teacherMapper;
    private final ClassTeacherMapper classTeacherMapper;
    private final TeachingClassMapper teachingClassMapper;

    public ClassRoleDataScopeExpander(TeacherMapper teacherMapper,
                                      ClassTeacherMapper classTeacherMapper,
                                      TeachingClassMapper teachingClassMapper) {
        this.teacherMapper = teacherMapper;
        this.classTeacherMapper = classTeacherMapper;
        this.teachingClassMapper = teachingClassMapper;
    }

    @Override
    public String dimensionKey() {
        return ClassScopeGuard.DIMENSION_KEY;
    }

    @Override
    public DataScopeAssignment expand(DataScopeContext context, DataScopeAssignment assignment) {
        if (assignment == null || !DataScopeLevel.RELATED.equals(assignment.level())) {
            return assignment;
        }
        Set<Long> merged = new LinkedHashSet<>(assignment.values());
        if (context == null || context.userId() == null || context.institutionId() == null) {
            return new DataScopeAssignment(DataScopeLevel.CUSTOM, merged);
        }
        List<TeacherEntity> teachers = teacherMapper.selectList(new LambdaQueryWrapper<TeacherEntity>()
            .eq(TeacherEntity::getInstitutionId, context.institutionId())
            .eq(TeacherEntity::getUserId, context.userId()));
        List<Long> teacherIds = teachers.stream()
            .map(TeacherEntity::getId)
            .filter(Objects::nonNull)
            .distinct()
            .toList();
        if (teacherIds.isEmpty()) {
            return new DataScopeAssignment(DataScopeLevel.CUSTOM, merged);
        }
        LocalDate today = LocalDate.now();
        List<ClassTeacherEntity> relations = classTeacherMapper.selectList(
                new LambdaQueryWrapper<ClassTeacherEntity>()
                    .eq(ClassTeacherEntity::getInstitutionId, context.institutionId())
                    .in(ClassTeacherEntity::getTeacherId, teacherIds)
                    .eq(ClassTeacherEntity::getStatus, CommonStatus.ACTIVE))
            .stream()
            .filter(relation -> relation.getLeftAt() == null || !relation.getLeftAt().isBefore(today))
            .toList();
        List<Long> classIds = relations.stream()
            .map(ClassTeacherEntity::getClassId)
            .filter(Objects::nonNull)
            .distinct()
            .toList();
        if (classIds.isEmpty()) {
            return new DataScopeAssignment(DataScopeLevel.CUSTOM, merged);
        }
        List<TeachingClassEntity> existing = teachingClassMapper.selectList(
            new LambdaQueryWrapper<TeachingClassEntity>()
                .eq(TeachingClassEntity::getInstitutionId, context.institutionId())
                .in(TeachingClassEntity::getId, classIds));
        for (TeachingClassEntity teachingClass : existing) {
            if (teachingClass.getId() != null) {
                merged.add(teachingClass.getId());
            }
        }
        return new DataScopeAssignment(DataScopeLevel.CUSTOM, merged);
    }
}
