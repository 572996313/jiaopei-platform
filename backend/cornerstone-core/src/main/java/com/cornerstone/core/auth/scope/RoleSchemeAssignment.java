package com.cornerstone.core.auth.scope;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * 登录时按角色解析出的方案维度表：每个角色参与哪些维度。
 *
 * <p>多角色取并集：某维度只要有任意一个角色参与，就用这些参与角色的授权行做合并；
 * 未参与的角色不参与 {@link RoleDataScopeRowLoader#combine} 的判断，避免把「不在本方案」
 * 误判成「未配置 → 不限制」。</p>
 *
 * @param legacyAll           true=一个方案都没有（历史/未迁移部署），所有角色参与全部维度
 * @param dimensionKeysByRole 角色ID → 参与维度；{@code legacyAll=true} 时无意义
 */
public record RoleSchemeAssignment(
    boolean legacyAll,
    Map<Long, Set<String>> dimensionKeysByRole
) {

    public static RoleSchemeAssignment legacy() {
        return new RoleSchemeAssignment(true, Map.of());
    }

    /** 该角色是否参与某维度。 */
    public boolean applies(String dimensionKey, Long roleId) {
        if (legacyAll) {
            return true;
        }
        Set<String> keys = dimensionKeysByRole.get(roleId);
        return keys != null && keys.contains(dimensionKey);
    }

    /**
     * 某维度下的参与角色；为空表示该维度对当前用户不适用，调用方应直接跳过。
     */
    public Set<Long> participatingRoles(String dimensionKey, Collection<Long> roleIds) {
        if (roleIds == null || roleIds.isEmpty()) {
            return Set.of();
        }
        if (legacyAll) {
            return new LinkedHashSet<>(roleIds);
        }
        Set<Long> result = new LinkedHashSet<>();
        for (Long roleId : roleIds) {
            if (applies(dimensionKey, roleId)) {
                result.add(roleId);
            }
        }
        return result;
    }
}
