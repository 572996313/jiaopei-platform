package com.cornerstone.core.auth.scope;

import java.util.Collection;

/**
 * 解析数据范围时需要的登录用户上下文。
 *
 * <p>档位以用户为锚点（本人机构 / 本人部门 / 本人账号），所以解析器必须拿到这些值；
 * 只传机构不足以表达「部门级」「个人级」。</p>
 *
 * @param userId        登录用户ID；个人级用
 * @param institutionId 登录机构ID
 * @param departmentId  登录用户所属部门；null = 未分配部门
 * @param roleIds       该用户当前生效的角色ID
 */
public record DataScopeContext(
    Long userId,
    Long institutionId,
    Long departmentId,
    Collection<Long> roleIds
) {

    /** 换一组参与角色；按维度过滤方案后，只把参与该维度的角色交给解析器。 */
    public DataScopeContext withRoleIds(Collection<Long> activeRoleIds) {
        return new DataScopeContext(userId, institutionId, departmentId, activeRoleIds);
    }
}
