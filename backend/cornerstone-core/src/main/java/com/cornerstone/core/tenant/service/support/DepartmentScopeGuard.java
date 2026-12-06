package com.cornerstone.core.tenant.service.support;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.cornerstone.core.auth.context.AuthContext;
import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.auth.scope.DataScopeAssignment;
import com.cornerstone.core.auth.scope.DataScopeLevel;
import java.util.Objects;
import java.util.Set;

/**
 * 部门数据范围的查询收口：六档全开，锚点是「登录用户的部门」。
 *
 * <pre>
 * 企业级        → 登录机构内的全部数据（institution_id = 本人机构）
 * 企业及以下级  → 登录机构及其下级组织（org_path 子树）
 * 部门级        → 本人部门（department_id = 本人部门）
 * 部门及以下级  → 本人部门及其下级部门（dept_path 子树）
 * 个人级        → 只到本人（owner_id = 本人账号）
 * 自定义        → 管理员勾选的部门白名单
 * </pre>
 *
 * <p>子树一律在 SQL 里用当前路径展开（{@link TenantTreeSql}），不把路径写进登录快照：
 * 组织/部门被移动后立即生效。未配置、未分配部门、白名单为空一律按拒绝处理
 * （{@code 1 = 0}）——失败方向必须是收紧，不能因为缺一个字段就放开整库。</p>
 *
 * <p>调用方必须同时给出三列：机构列、部门列、归属人列。不同表的列名不同，由调用方传入；
 * 列引用来自实体元数据，不接受客户端输入。</p>
 */
public final class DepartmentScopeGuard {

    public static final String DIMENSION_KEY = "DEPARTMENT";
    private static final String PLATFORM_ADMIN_ROLE = "PLATFORM_ADMIN";

    private DepartmentScopeGuard() {
    }

    /** 当前登录会话里该维度的范围；null = 未配置（等同企业级）。 */
    public static DataScopeAssignment assignment() {
        return AuthContext.currentUser().map(user -> user.dataScope(DIMENSION_KEY)).orElse(null);
    }

    /** 生效档位；未配置时为企业级。 */
    public static String level() {
        DataScopeAssignment assignment = assignment();
        return assignment == null ? DataScopeLevel.ALL : assignment.level();
    }

    public static <T> void apply(LambdaQueryWrapper<T> wrapper,
                                 SFunction<T, Long> institutionColumn,
                                 SFunction<T, Long> departmentColumn,
                                 SFunction<T, Long> ownerColumn) {
        Plan plan = plan();
        if (plan == null) {
            return;
        }
        if (plan.denyAll()) {
            wrapper.apply("1 = 0");
            return;
        }
        switch (plan.kind()) {
            case INSTITUTION -> wrapper.eq(institutionColumn, plan.institutionId());
            case INSTITUTION_SUBTREE -> {
                if (plan.values().isEmpty()) {
                    wrapper.inSql(institutionColumn, plan.subtreeSql());
                } else {
                    wrapper.and(w -> w.inSql(institutionColumn, plan.subtreeSql())
                        .or().in(institutionColumn, plan.values()));
                }
            }
            case DEPARTMENT -> wrapper.eq(departmentColumn, plan.departmentId());
            case DEPARTMENT_SUBTREE -> {
                if (plan.values().isEmpty()) {
                    wrapper.inSql(departmentColumn, plan.subtreeSql());
                } else {
                    wrapper.and(w -> w.inSql(departmentColumn, plan.subtreeSql())
                        .or().in(departmentColumn, plan.values()));
                }
            }
            case OWNER -> wrapper.eq(ownerColumn, plan.ownerId());
            case DEPARTMENT_WHITELIST -> wrapper.in(departmentColumn, plan.values());
            default -> wrapper.apply("1 = 0");
        }
    }

    public static <T> void apply(QueryWrapper<T> wrapper,
                                 String institutionColumn,
                                 String departmentColumn,
                                 String ownerColumn) {
        Plan plan = plan();
        if (plan == null) {
            return;
        }
        if (plan.denyAll()) {
            wrapper.apply("1 = 0");
            return;
        }
        switch (plan.kind()) {
            case INSTITUTION -> wrapper.eq(institutionColumn, plan.institutionId());
            case INSTITUTION_SUBTREE -> {
                if (plan.values().isEmpty()) {
                    wrapper.inSql(institutionColumn, plan.subtreeSql());
                } else {
                    wrapper.and(w -> w.inSql(institutionColumn, plan.subtreeSql())
                        .or().in(institutionColumn, plan.values()));
                }
            }
            case DEPARTMENT -> wrapper.eq(departmentColumn, plan.departmentId());
            case DEPARTMENT_SUBTREE -> {
                if (plan.values().isEmpty()) {
                    wrapper.inSql(departmentColumn, plan.subtreeSql());
                } else {
                    wrapper.and(w -> w.inSql(departmentColumn, plan.subtreeSql())
                        .or().in(departmentColumn, plan.values()));
                }
            }
            case OWNER -> wrapper.eq(ownerColumn, plan.ownerId());
            case DEPARTMENT_WHITELIST -> wrapper.in(departmentColumn, plan.values());
            default -> wrapper.apply("1 = 0");
        }
    }

    private static Plan plan() {
        AuthenticatedUser user = AuthContext.currentUser().orElse(null);
        if (user == null || isPlatformAdmin(user)) {
            return null;
        }
        DataScopeAssignment assignment = user.dataScope(DIMENSION_KEY);
        if (assignment == null || DataScopeLevel.ALL.equals(assignment.level())) {
            Long own = user.orgId();
            return own == null ? Plan.deny() : Plan.institution(own);
        }
        String level = assignment.level();
        Set<Long> values = assignment.values();
        if (DataScopeLevel.ORG_AND_BELOW.equals(level)) {
            Long own = user.orgId();
            return own == null ? Plan.deny()
                : Plan.institutionSubtree(TenantTreeSql.institutionSubtreeSql(own), values);
        }
        if (DataScopeLevel.DEPT.equals(level)) {
            Long departmentId = user.departmentId();
            return departmentId == null ? Plan.deny() : Plan.department(departmentId);
        }
        if (DataScopeLevel.DEPT_AND_BELOW.equals(level)) {
            Long departmentId = user.departmentId();
            return departmentId == null ? Plan.deny()
                : Plan.departmentSubtree(TenantTreeSql.departmentSubtreeSql(departmentId), values);
        }
        if (DataScopeLevel.SELF.equals(level)) {
            Long userId = user.userId();
            return userId == null ? Plan.deny() : Plan.owner(userId);
        }
        // 自定义档，以及脏档位（按最窄处理，避免权限意外放大）
        return values.isEmpty() ? Plan.deny() : Plan.departmentWhitelist(values);
    }

    private static boolean isPlatformAdmin(AuthenticatedUser user) {
        return user.roles() != null && user.roles().contains(PLATFORM_ADMIN_ROLE);
    }

    private enum Kind {
        INSTITUTION, INSTITUTION_SUBTREE, DEPARTMENT, DEPARTMENT_SUBTREE, OWNER, DEPARTMENT_WHITELIST
    }

    private record Plan(Kind kind, Long institutionId, Long departmentId, Long ownerId,
                        String subtreeSql, Set<Long> values, boolean denyAll) {

        static Plan institution(Long institutionId) {
            return new Plan(Kind.INSTITUTION, institutionId, null, null, null, Set.of(), false);
        }

        static Plan institutionSubtree(String sql, Set<Long> values) {
            return new Plan(Kind.INSTITUTION_SUBTREE, null, null, null, sql, copy(values), false);
        }

        static Plan department(Long departmentId) {
            return new Plan(Kind.DEPARTMENT, null, departmentId, null, null, Set.of(), false);
        }

        static Plan departmentSubtree(String sql, Set<Long> values) {
            return new Plan(Kind.DEPARTMENT_SUBTREE, null, null, null, sql, copy(values), false);
        }

        static Plan owner(Long ownerId) {
            return new Plan(Kind.OWNER, null, null, ownerId, null, Set.of(), false);
        }

        static Plan departmentWhitelist(Set<Long> values) {
            return new Plan(Kind.DEPARTMENT_WHITELIST, null, null, null, null, copy(values), false);
        }

        static Plan deny() {
            return new Plan(null, null, null, null, null, Set.of(), true);
        }

        private static Set<Long> copy(Set<Long> values) {
            if (values == null) {
                return Set.of();
            }
            return Set.copyOf(values.stream().filter(Objects::nonNull).toList());
        }
    }
}
