package com.cornerstone.module.education.support;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.cornerstone.core.auth.context.AuthContext;
import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.auth.scope.DataScopeAssignment;
import com.cornerstone.core.auth.scope.DataScopeLevel;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 班级数据范围强制收口。
 *
 * <p>与 {@code CampusScopeGuard} 同构：登录快照里的 CLASS 维度是唯一事实源，前端传来的 classId
 * 只是额外筛选条件。受限且白名单为空时按拒绝处理（{@code 1 = 0} / 403），
 * 不能因为删班、清空授权反而变成“看全部”。</p>
 *
 * <p>班级维度与校区维度是<b>叠加收窄</b>关系：两个守卫都加到同一个 wrapper 上，
 * 最终的可见班级 = 校区允许的班级 ∩ 班级白名单。班级白名单不能跨出校区范围。</p>
 */
public final class ClassScopeGuard {

    public static final String DIMENSION_KEY = "CLASS";

    private ClassScopeGuard() {
    }

    /** 当前登录会话里该维度的范围；null = 未配置（等同不限制）。 */
    public static DataScopeAssignment assignment() {
        return AuthContext.currentUser().map(user -> user.dataScope(DIMENSION_KEY)).orElse(null);
    }

    /** 是否受班级范围限制；无登录态（纯单测）视为不限制。 */
    public static boolean restricted() {
        return classIds() != null;
    }

    /** null=不限制；非 null=白名单（空集表示没有任何可见班级）。 */
    public static Set<Long> classIds() {
        DataScopeAssignment assignment = assignment();
        if (assignment == null || DataScopeLevel.ALL.equals(assignment.level())) {
            return null;
        }
        return assignment.values();
    }

    public static boolean canAccess(Long classId) {
        Set<Long> ids = classIds();
        return ids == null || (classId != null && ids.contains(classId));
    }

    /** 非空班级列：受限时追加 {@code class_id IN (...)}。 */
    public static <T> void apply(LambdaQueryWrapper<T> wrapper, SFunction<T, Long> column) {
        Set<Long> ids = classIds();
        if (ids == null) {
            return;
        }
        if (ids.isEmpty()) {
            wrapper.apply("1 = 0");
            return;
        }
        wrapper.in(column, ids);
    }

    /** 非空班级列（字符串列名版）：供注解驱动的 QueryDefinition 使用。 */
    public static <T> void apply(QueryWrapper<T> wrapper, String column) {
        Set<Long> ids = classIds();
        if (ids == null) {
            return;
        }
        if (ids.isEmpty()) {
            wrapper.apply("1 = 0");
            return;
        }
        wrapper.in(column, ids);
    }

    /**
     * 只带 student_id 的表：经班级名册子查询收窄。
     * 子查询里的 ID 来自服务端会话快照，均为数字，不存在拼接注入。
     */
    public static <T> void applyStudentIds(LambdaQueryWrapper<T> wrapper, SFunction<T, Long> studentIdColumn) {
        String sql = studentIdsSql();
        if (sql == null) {
            return;
        }
        if (sql.isEmpty()) {
            wrapper.apply("1 = 0");
            return;
        }
        wrapper.inSql(studentIdColumn, sql);
    }

    /** 只带 student_id 的表（字符串列名版）。 */
    public static <T> void applyStudentIds(QueryWrapper<T> wrapper, String studentIdColumn) {
        String sql = studentIdsSql();
        if (sql == null) {
            return;
        }
        if (sql.isEmpty()) {
            wrapper.apply("1 = 0");
            return;
        }
        wrapper.inSql(studentIdColumn, sql);
    }

    /** 哨兵列（如价目 0=全班级通用）：哨兵行对所有受限用户可见，但不能由受限角色维护。 */
    public static <T> void applyWithAllSentinel(LambdaQueryWrapper<T> wrapper,
                                                SFunction<T, Long> column,
                                                long allValue) {
        Set<Long> ids = classIds();
        if (ids == null) {
            return;
        }
        if (ids.isEmpty()) {
            wrapper.apply("1 = 0");
            return;
        }
        wrapper.and(w -> w.eq(column, allValue).or().in(column, ids));
    }

    /** 哨兵列（字符串列名版，如价目 0=全班级通用）：哨兵行对所有受限用户可见。 */
    public static <T> void applyWithAllSentinel(QueryWrapper<T> wrapper, String column, long allValue) {
        Set<Long> ids = classIds();
        if (ids == null) {
            return;
        }
        if (ids.isEmpty()) {
            wrapper.apply("1 = 0");
            return;
        }
        wrapper.and(w -> w.eq(column, allValue).or().in(column, ids));
    }

    /** 哨兵列的写校验：受限角色不能写「全班级通用」，目标班级必须在白名单内。 */
    public static void assertClassOrAll(long classId, String subject, long allValue) {
        Set<Long> ids = classIds();
        if (ids == null) {
            return;
        }
        if (classId == allValue) {
            throw new BusinessException(ResultCode.FORBIDDEN,
                "当前角色无权维护全班级通用的" + subject);
        }
        if (!ids.contains(classId)) {
            throw new BusinessException(ResultCode.FORBIDDEN, "无权访问其他班级的" + subject);
        }
    }

    /** 校验目标班级在范围内；提示用业务对象中文名，不暴露雪花 ID。 */
    public static void assertClass(Long classId, String subject) {
        Set<Long> ids = classIds();
        if (ids != null && (classId == null || !ids.contains(classId))) {
            throw new BusinessException(ResultCode.FORBIDDEN, "无权访问其他班级的" + subject);
        }
    }

    /** 新建班级等只有不受限角色能做的动作。 */
    public static void assertUnrestricted(String action) {
        if (restricted()) {
            throw new BusinessException(ResultCode.FORBIDDEN, "当前角色无权" + action);
        }
    }

    /** 经名册返回可见学员 ID 的子查询；null=不限制，空串=没有任何可见学员。 */
    private static String studentIdsSql() {
        Set<Long> ids = classIds();
        if (ids == null) {
            return null;
        }
        Long institutionId = AuthContext.currentUser().map(AuthenticatedUser::orgId).orElse(null);
        if (ids.isEmpty() || institutionId == null) {
            return "";
        }
        return "SELECT student_id FROM jp_class_student WHERE deleted = 0"
            + " AND institution_id = " + institutionId
            + " AND class_id IN (" + joinIds(ids) + ")";
    }

    private static String joinIds(Set<Long> ids) {
        return ids.stream().map(String::valueOf).collect(Collectors.joining(","));
    }
}
