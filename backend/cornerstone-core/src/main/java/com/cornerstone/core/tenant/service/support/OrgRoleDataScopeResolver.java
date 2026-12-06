package com.cornerstone.core.tenant.service.support;

import com.cornerstone.core.auth.scope.DataScopeContext;
import com.cornerstone.core.auth.scope.ResolvedDataScope;
import com.cornerstone.core.auth.scope.RoleDataScopeResolver;
import com.cornerstone.core.auth.scope.RoleDataScopeRowLoader;
import org.springframework.stereotype.Component;

/**
 * 组织维度的登录快照解析。
 *
 * <p>「本机构」档位由 {@link RoleDataScopeRowLoader#combine} 归并为「不限制」（业务表本来就按
 * 登录机构收口，见 {@code InstitutionScopeGuard}）；只有「本机构及下级」与「指定组织」
 * 会写进快照，由 {@link OrgScopeGuard} 在查询时展开。</p>
 */
@Component("orgRoleDataScopeResolver")
public class OrgRoleDataScopeResolver implements RoleDataScopeResolver {

    private final RoleDataScopeRowLoader rowLoader;

    public OrgRoleDataScopeResolver(RoleDataScopeRowLoader rowLoader) {
        this.rowLoader = rowLoader;
    }

    @Override
    public String dimensionKey() {
        return OrgScopeGuard.DIMENSION_KEY;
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
