package com.cornerstone.core.tenant.service.support;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.cornerstone.core.auth.context.AuthContext;
import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.auth.scope.DataScopeAssignment;
import com.cornerstone.core.auth.scope.DataScopeLevel;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import java.util.Objects;
import java.util.Set;

/**
 * 组织数据范围的查询收口。
 *
 * <p>可见机构集合恒为 <b>锚点(档位) ∪ 自定义白名单</b>：</p>
 * <ul>
 *   <li>未配置 / 企业级 ＝ 登录机构自身。这里必须真的加上 {@code institution_id = 本人机构}，
 *       不能因为「没配置」就不追加条件——底座自己的用户列表等查询没有别处的机构收口，
 *       少一个条件就是跨租户读全表；</li>
 *   <li>企业及以下级 ＝ 登录机构及其下级组织，按 {@code org_path} 在 SQL 里展开，
 *       组织被移动后立即生效，不依赖登录快照里的旧路径；</li>
 *   <li>自定义 ＝ 管理员显式勾选的组织，白名单为空时按拒绝处理（{@code 1 = 0}）。</li>
 * </ul>
 *
 * <p>做成静态工具类而不是注入的 Bean：与 {@code CampusScopeGuard} 一致，几十处业务服务的
 * Mockito 夹具都是手工 new 的，加构造参数会无谓地扩散改动；读 SecurityContext 不需要容器参与。</p>
 *
 * <p>平台管理员与无登录态（纯单测）一律不追加条件。写操作的归属校验仍走
 * {@code InstitutionScopeGuard.assertOwn}，即非平台管理员只能写本机构——
 * 本阶段「企业及以下级」只放宽读，不放宽写。</p>
 */
public final class OrgScopeGuard {

    public static final String DIMENSION_KEY = "ORG";
    private static final String PLATFORM_ADMIN_ROLE = "PLATFORM_ADMIN";

    private OrgScopeGuard() {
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

    /** 非空归属机构列：按登录会话的组织范围收窄。 */
    public static <T> void apply(LambdaQueryWrapper<T> wrapper, SFunction<T, Long> column) {
        Plan plan = plan();
        if (plan == null) {
            return;
        }
        if (plan.denyAll()) {
            wrapper.apply("1 = 0");
            return;
        }
        if (plan.subtreeSql() != null) {
            if (plan.values().isEmpty()) {
                wrapper.inSql(column, plan.subtreeSql());
            } else {
                wrapper.and(w -> w.inSql(column, plan.subtreeSql()).or().in(column, plan.values()));
            }
            return;
        }
        if (plan.own() != null) {
            wrapper.eq(column, plan.own());
            return;
        }
        wrapper.in(column, plan.values());
    }

    /** 非空归属机构列（字符串列名版，供注解驱动的 QueryDefinition 使用）。 */
    public static <T> void apply(QueryWrapper<T> wrapper, String column) {
        Plan plan = plan();
        if (plan == null) {
            return;
        }
        if (plan.denyAll()) {
            wrapper.apply("1 = 0");
            return;
        }
        if (plan.subtreeSql() != null) {
            if (plan.values().isEmpty()) {
                wrapper.inSql(column, plan.subtreeSql());
            } else {
                wrapper.and(w -> w.inSql(column, plan.subtreeSql()).or().in(column, plan.values()));
            }
            return;
        }
        if (plan.own() != null) {
            wrapper.eq(column, plan.own());
            return;
        }
        wrapper.in(column, plan.values());
    }

    /**
     * 生成与 {@link #apply(QueryWrapper, String)} 同口径的 SQL 条件片段，
     * 供数据范围拦截器（AUTO / 影子模式）使用。
     *
     * @param qualifiedColumn 带表别名的列引用，如 {@code c.institution_id}
     * @return null = 不限制（平台管理员 / 无登录态）；其余返回可解析的条件
     */
    public static String conditionSql(String qualifiedColumn) {
        Plan plan = plan();
        if (plan == null) {
            return null;
        }
        if (plan.denyAll()) {
            return "1 = 0";
        }
        if (plan.subtreeSql() != null) {
            if (plan.values().isEmpty()) {
                return qualifiedColumn + " IN (" + plan.subtreeSql() + ")";
            }
            return "(" + qualifiedColumn + " IN (" + plan.subtreeSql() + ") OR "
                + qualifiedColumn + " IN (" + joinValues(plan.values()) + "))";
        }
        if (plan.own() != null) {
            return qualifiedColumn + " = " + plan.own();
        }
        return qualifiedColumn + " IN (" + joinValues(plan.values()) + ")";
    }

    private static String joinValues(Set<Long> values) {
        return values.stream().sorted().map(String::valueOf)
            .collect(java.util.stream.Collectors.joining(","));
    }

    /**
     * 客户端显式传了机构筛选时的校验：不能借筛选参数绕过范围。
     *
     * <p>非平台管理员只能筛本机构或自定义白名单里的机构。企业及以下级不做前置拦截——
     * 子树范围要查库才能确认，这里放行后由查询条件与子树求交，筛了子树外的机构只会得到空结果，
     * 失败方向仍是收紧。拦截本身只是把「空结果」提前成 403，不是安全边界。</p>
     */
    public static void assertFilterable(Long requestedInstitutionId, String subject) {
        AuthenticatedUser user = AuthContext.currentUser().orElse(null);
        if (user == null || isPlatformAdmin(user) || requestedInstitutionId == null) {
            return;
        }
        if (Objects.equals(requestedInstitutionId, user.orgId())) {
            return;
        }
        DataScopeAssignment assignment = user.dataScope(DIMENSION_KEY);
        if (assignment != null) {
            if (DataScopeLevel.ORG_AND_BELOW.equals(assignment.level())) {
                return;
            }
            if (assignment.values().contains(requestedInstitutionId)) {
                return;
            }
        }
        throw new BusinessException(ResultCode.FORBIDDEN, "无权访问其他机构的" + subject);
    }

    /**
     * 把登录会话的组织范围折算成一次查询条件。
     *
     * @return null = 不追加条件（平台管理员 / 无登录态）
     */
    private static Plan plan() {
        AuthenticatedUser user = AuthContext.currentUser().orElse(null);
        if (user == null || isPlatformAdmin(user)) {
            return null;
        }
        DataScopeAssignment assignment = user.dataScope(DIMENSION_KEY);
        if (assignment == null || DataScopeLevel.ALL.equals(assignment.level())) {
            // 未配置或显式企业级：只到登录机构。缺机构归属时按拒绝处理，不能放开整表
            Long own = user.orgId();
            return own == null ? Plan.deny() : Plan.own(own);
        }
        if (DataScopeLevel.ORG_AND_BELOW.equals(assignment.level())) {
            Long own = user.orgId();
            if (own == null) {
                return Plan.deny();
            }
            return Plan.subtree(TenantTreeSql.institutionSubtreeSql(own), assignment.values());
        }
        // 自定义档，以及脏档位（按最窄处理，避免权限意外放大）
        Set<Long> values = assignment.values();
        return values.isEmpty() ? Plan.deny() : Plan.whitelist(values);
    }

    private static boolean isPlatformAdmin(AuthenticatedUser user) {
        return user.roles() != null && user.roles().contains(PLATFORM_ADMIN_ROLE);
    }

    /** 一次查询的收窄方式。 */
    private record Plan(Long own, String subtreeSql, Set<Long> values, boolean denyAll) {

        static Plan own(Long institutionId) {
            return new Plan(institutionId, null, Set.of(), false);
        }

        static Plan subtree(String sql, Set<Long> values) {
            return new Plan(null, sql, copy(values), false);
        }

        static Plan whitelist(Set<Long> values) {
            return new Plan(null, null, copy(values), false);
        }

        static Plan deny() {
            return new Plan(null, null, Set.of(), true);
        }

        private static Set<Long> copy(Set<Long> values) {
            if (values == null) {
                return Set.of();
            }
            return Set.copyOf(values.stream().filter(Objects::nonNull).toList());
        }
    }
}
