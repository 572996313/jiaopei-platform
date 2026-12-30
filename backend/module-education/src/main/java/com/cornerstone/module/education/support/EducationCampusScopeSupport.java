package com.cornerstone.module.education.support;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.cornerstone.core.auth.context.AuthContext;
import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.module.education.domain.entity.ClassStudentEntity;
import com.cornerstone.module.education.domain.entity.StudentEntity;
import com.cornerstone.module.education.domain.entity.TeachingClassEntity;
import com.cornerstone.module.education.mapper.ClassStudentMapper;
import com.cornerstone.module.education.mapper.TeachingClassMapper;
import com.cornerstone.module.organization.service.support.CampusScopeGuard;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 教务侧没有 campus_id / class_id 的表（学员/学员关系）如何经班级推导范围。
 *
 * <p>可见口径恒为两个维度<b>同时收窄</b>：
 * 校区允许的班级 ∩ 班级白名单。任一维度未配置则不参与；两个都未配置才不追加条件。
 * 学员可见 = 至少有一条班级名册关联同时落在两个范围内；
 * 写侧更严格：学员的所有班级关联都必须落在范围内，避免一个班级管理员改到其他班级的共享档案。</p>
 *
 * <p>V109 起报名台账并入名册，学员归属只认 {@code jp_class_student}，不再有第二张关系表。</p>
 */
public final class EducationCampusScopeSupport {

    private EducationCampusScopeSupport() {
    }

    /** 班级学员/考勤：按 class_id 收窄；校区与班级两个维度叠加。 */
    public static <T> void applyClassVisible(LambdaQueryWrapper<T> wrapper,
                                             SFunction<T, Long> classIdColumn) {
        CampusScopeGuard.applyClassIds(wrapper, classIdColumn);
        ClassScopeGuard.apply(wrapper, classIdColumn);
    }

    /** 班级学员/考勤（字符串列名版）：供注解驱动的 QueryDefinition 使用。 */
    public static <T> void applyClassVisible(QueryWrapper<T> wrapper, String classIdColumn) {
        CampusScopeGuard.applyClassIds(wrapper, classIdColumn);
        ClassScopeGuard.apply(wrapper, classIdColumn);
    }

    /** 学员列表：存在任一班级名册关联同时落在校区与班级范围内。 */
    public static void applyStudentVisible(LambdaQueryWrapper<StudentEntity> wrapper) {
        ScopeCondition condition = scopeCondition();
        if (condition == null) {
            return;
        }
        if (condition.denyAll()) {
            wrapper.apply("1 = 0");
            return;
        }
        wrapper.exists(condition.existsSql("jp_student.id"));
    }

    /**
     * 学员列表（字符串列名版，wrapper 泛型不限）：供注解驱动的 QueryDefinition 与
     * 通用列表前置校验 hook 使用；这里只追加 EXISTS 条件，不依赖实体泛型。
     */
    public static void applyStudentVisible(QueryWrapper<?> wrapper) {
        ScopeCondition condition = scopeCondition();
        if (condition == null) {
            return;
        }
        if (condition.denyAll()) {
            wrapper.apply("1 = 0");
            return;
        }
        wrapper.exists(condition.existsSql("jp_student.id"));
    }

    /** 只带 student_id 的关系表（家长/账号关联）：按学员可见性收窄。 */
    public static <T> void applyStudentIdVisible(LambdaQueryWrapper<T> wrapper,
                                                 SFunction<T, Long> studentIdColumn) {
        String sql = visibleStudentSql();
        if (sql == null) {
            return;
        }
        if (sql.isEmpty()) {
            wrapper.apply("1 = 0");
            return;
        }
        wrapper.inSql(studentIdColumn, sql);
    }

    /** 只带 student_id 的关系表（字符串列名版）。 */
    public static <T> void applyStudentIdVisible(QueryWrapper<T> wrapper, String studentIdColumn) {
        String sql = visibleStudentSql();
        if (sql == null) {
            return;
        }
        if (sql.isEmpty()) {
            wrapper.apply("1 = 0");
            return;
        }
        wrapper.inSql(studentIdColumn, sql);
    }

    /** 学员详情/编辑/删除：所有班级关联都必须在可见范围内。 */
    public static void assertStudentWritable(ClassStudentMapper classStudentMapper,
                                             TeachingClassMapper teachingClassMapper,
                                             Long studentId) {
        Set<Long> campusIds = CampusScopeGuard.campusIds();
        Set<Long> classIds = ClassScopeGuard.classIds();
        if (campusIds == null && classIds == null) {
            return;
        }
        if ((campusIds != null && campusIds.isEmpty()) || (classIds != null && classIds.isEmpty())) {
            throw new BusinessException(ResultCode.FORBIDDEN, "当前角色没有任何可访问的班级");
        }
        Set<Long> studentClassIds = new LinkedHashSet<>();
        classStudentMapper.selectList(new LambdaQueryWrapper<ClassStudentEntity>()
                .eq(ClassStudentEntity::getStudentId, studentId))
            .forEach(item -> studentClassIds.add(item.getClassId()));
        if (studentClassIds.isEmpty()) {
            throw new BusinessException(ResultCode.FORBIDDEN,
                "该学员尚未归属任何班级，当前角色无权维护");
        }
        if (classIds != null && !classIds.containsAll(studentClassIds)) {
            throw new BusinessException(ResultCode.FORBIDDEN,
                "该学员同时属于其他班级，当前角色无权维护");
        }
        if (campusIds != null) {
            List<TeachingClassEntity> classes = teachingClassMapper.selectBatchIds(studentClassIds);
            for (TeachingClassEntity teachingClass : classes) {
                if (teachingClass.getCampusId() == null
                    || !campusIds.contains(teachingClass.getCampusId())) {
                    throw new BusinessException(ResultCode.FORBIDDEN,
                        "该学员同时属于其他校区的班级，当前角色无权维护");
                }
            }
        }
    }

    /** 报名/班级学员/考勤写侧：目标班级必须在可见范围内。 */
    public static void assertClassWritable(TeachingClassEntity teachingClass, String subject) {
        if (teachingClass == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, subject + "不存在");
        }
        CampusScopeGuard.assertCampus(teachingClass.getCampusId(), subject);
        ClassScopeGuard.assertClass(teachingClass.getId(), subject);
    }

    /** 判断一组班级是否全部落在可见范围内，供批量写操作使用。 */
    public static void assertClassesWritable(List<TeachingClassEntity> classes, String subject) {
        for (TeachingClassEntity teachingClass : classes) {
            assertClassWritable(teachingClass, subject);
        }
    }

    /** 经名册返回可见学员 ID 的子查询；null=不限制，空串=没有任何可见学员。 */
    private static String visibleStudentSql() {
        ScopeCondition condition = scopeCondition();
        if (condition == null) {
            return null;
        }
        if (condition.denyAll()) {
            return "";
        }
        return "SELECT s.id FROM jp_student s WHERE s.deleted = 0 AND " + condition.existsSql("s.id");
    }

    private static ScopeCondition scopeCondition() {
        Set<Long> campusIds = CampusScopeGuard.campusIds();
        Set<Long> classIds = ClassScopeGuard.classIds();
        if (campusIds == null && classIds == null) {
            return null;
        }
        Long institutionId = AuthContext.currentUser()
            .map(AuthenticatedUser::orgId)
            .orElse(null);
        return staticCondition(institutionId, campusIds, classIds);
    }

    /**
     * 按显式给的维度白名单构造同一段可见范围条件。
     *
     * <p>守卫路径与权限解释器的行数估算共用这里，保证「解释器说能看到 N 行」
     * 与真实查询完全同口径。{@code campusIds}/{@code classIds} 传 null = 该维度不限制。</p>
     */
    public static ScopeCondition staticCondition(Long institutionId,
                                                 Set<Long> campusIds,
                                                 Set<Long> classIds) {
        if (campusIds == null && classIds == null) {
            return null;
        }
        return new ScopeCondition(institutionId, campusIds, classIds);
    }

    /**
     * 一次查询的可见范围；两个维度都为空集时直接拒绝。
     *
     * <p>公开给权限解释器的行数计数器复用，字段与 {@link #scopeCondition()} 的语义一致。</p>
     */
    public record ScopeCondition(Long institutionId, Set<Long> campusIds, Set<Long> classIds) {

        public boolean denyAll() {
            return institutionId == null
                || (campusIds != null && campusIds.isEmpty())
                || (classIds != null && classIds.isEmpty());
        }

        public String existsSql(String studentRef) {
            StringBuilder sql = new StringBuilder()
                .append("SELECT 1 FROM jp_class_student cs")
                .append(" JOIN jp_class c ON c.id = cs.class_id")
                .append(" WHERE cs.student_id = ").append(studentRef)
                .append(" AND cs.deleted = 0 AND c.deleted = 0")
                .append(" AND c.institution_id = ").append(institutionId);
            if (campusIds != null) {
                sql.append(" AND c.campus_id IN (").append(join(campusIds)).append(")");
            }
            if (classIds != null) {
                sql.append(" AND c.id IN (").append(join(classIds)).append(")");
            }
            return sql.toString();
        }

        private static String join(Set<Long> ids) {
            return ids.stream().filter(Objects::nonNull).map(String::valueOf)
                .collect(Collectors.joining(","));
        }
    }
}
