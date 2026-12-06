package com.cornerstone.core.tenant.service.support;

import com.cornerstone.core.auth.scope.DataScopeContext;
import com.cornerstone.core.auth.scope.ResolvedDataScope;
import com.cornerstone.core.auth.scope.RoleDataScopeResolver;
import com.cornerstone.core.auth.scope.RoleDataScopeRowLoader;
import org.springframework.stereotype.Component;

/**
 * 部门维度的登录快照解析。
 *
 * <p>「企业级」与「个人级」等档位都写进快照，由 {@link DepartmentScopeGuard} 在查询时
 * 以登录用户为锚点展开——与组织维度不同，部门维度不能把「企业级」折算成「不限制」：
 * 业务表未必都按机构收口，缺了机构条件就会越界。</p>
 */
@Component("departmentRoleDataScopeResolver")
public class DepartmentRoleDataScopeResolver implements RoleDataScopeResolver {

    private final RoleDataScopeRowLoader rowLoader;

    public DepartmentRoleDataScopeResolver(RoleDataScopeRowLoader rowLoader) {
        this.rowLoader = rowLoader;
    }

    @Override
    public String dimensionKey() {
        return DepartmentScopeGuard.DIMENSION_KEY;
    }

    @Override
    public ResolvedDataScope resolve(DataScopeContext context) {
        if (context == null || context.institutionId() == null
            || context.roleIds() == null || context.roleIds().isEmpty()) {
            return null;
        }
        return rowLoader.resolve(context.institutionId(), context.roleIds(), dimensionKey());
    }
}
