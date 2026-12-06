package com.cornerstone.module.organization.service.support;

import com.cornerstone.core.auth.scope.DataScopeContext;
import com.cornerstone.core.auth.scope.ResolvedDataScope;
import com.cornerstone.core.auth.scope.RoleDataScopeResolver;
import com.cornerstone.core.auth.scope.RoleDataScopeRowLoader;
import org.springframework.stereotype.Component;

/**
 * 校区维度的登录快照解析。
 *
 * <p>并集口径逐角色判断：只要有一个角色没有配置或授了「企业级」，整体就不限制；
 * 否则把各角色的校区白名单并集返回。空角色列表视为不限制（这类用户本身也没有权限）。</p>
 */
@Component("campusRoleDataScopeResolver")
public class CampusRoleDataScopeResolver implements RoleDataScopeResolver {

    private final RoleDataScopeRowLoader rowLoader;

    public CampusRoleDataScopeResolver(RoleDataScopeRowLoader rowLoader) {
        this.rowLoader = rowLoader;
    }

    @Override
    public String dimensionKey() {
        return CampusScopeGuard.DIMENSION_KEY;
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
