package com.cornerstone.core.system.insight;

import com.cornerstone.core.auth.scope.DataScopeAssignment;
import java.util.Map;
import java.util.Set;

/**
 * 权限解释器传给行数计数器的上下文：目标账号的身份与解析完成的数据范围。
 *
 * @param userId        目标账号 ID
 * @param institutionId 目标账号所属机构
 * @param platformAdmin 目标账号是否持有平台管理员角色（true 时守卫全部旁路）
 * @param assignments   已按登录快照同口径解析并完成动态档位展开的范围；
 *                      维度缺席 = 该维度对目标账号不限制
 */
public record DataScopeInsight(
    Long userId,
    Long institutionId,
    boolean platformAdmin,
    Map<String, DataScopeAssignment> assignments
) {

    /** 某维度的白名单；null = 不限制，空集 = 没有任何可见节点（拒绝而非放开）。 */
    public Set<Long> values(String dimensionKey) {
        DataScopeAssignment assignment = assignments.get(dimensionKey);
        return assignment == null ? null : assignment.values();
    }
}
