package com.cornerstone.core.auth.context;

import com.cornerstone.core.auth.scope.DataScopeAssignment;
import com.cornerstone.core.auth.scope.DataScopeLevel;
import java.util.Map;
import java.util.Set;

/**
 * 登录会话里的身份与权限快照（Redis 为准，JWT 只做签名与过期校验）。
 *
 * <p>数据范围按维度分别存放，互不覆盖：{@code dataScopes} 的 key 是维度标识（CAMPUS / ORG /
 * DEPARTMENT …），只有受限维度才会出现。为兼容存量调用点，{@code dataScopeKey/dataScopeIds}
 * 继续保留，作为校区维度的镜像。</p>
 *
 * @param dataScopeKey 兼容字段：校区维度标识，如 CAMPUS；null=不限制
 * @param dataScopeIds 兼容字段：校区白名单；null=不限制，空集=没有任何可见节点（拒绝而非放开）
 * @param departmentId 所属部门；null=未分配。部门级/部门及以下级以它为锚点
 * @param dataScopes   各维度的数据范围；null 或缺失的维度=不限制
 */
public record AuthenticatedUser(
    Long userId,
    Long orgId,
    String username,
    Set<String> roles,
    Set<String> permissions,
    Boolean forceChangePassword,
    String portal,
    String dataScopeKey,
    Set<Long> dataScopeIds,
    Long departmentId,
    Map<String, DataScopeAssignment> dataScopes
) {

    /**
     * 兼容存量调用点：新增字段追加在末尾，旧构造默认不限制。
     * 新字段必须是引用类型，旧 Redis JSON 缺字段才能反序列化为 null（不能写成 boolean）。
     */
    public AuthenticatedUser(Long userId,
                             Long orgId,
                             String username,
                             Set<String> roles,
                             Set<String> permissions,
                             Boolean forceChangePassword,
                             String portal) {
        this(userId, orgId, username, roles, permissions, forceChangePassword, portal, null, null, null, null);
    }

    /** 兼容只带单个校区维度的存量调用点。 */
    public AuthenticatedUser(Long userId,
                             Long orgId,
                             String username,
                             Set<String> roles,
                             Set<String> permissions,
                             Boolean forceChangePassword,
                             String portal,
                             String dataScopeKey,
                             Set<Long> dataScopeIds) {
        this(userId, orgId, username, roles, permissions, forceChangePassword, portal,
            dataScopeKey, dataScopeIds, null, null);
    }

    /**
     * 取某个维度的范围；不限制返回 null。
     *
     * <p>校区维度优先读新结构，读不到时回落到兼容字段——上线前签发的会话只有兼容字段，
     * 直接按新结构判断会让老会话在整个令牌有效期内失去校区限制。</p>
     */
    public DataScopeAssignment dataScope(String dimensionKey) {
        if (dataScopes != null) {
            DataScopeAssignment assignment = dataScopes.get(dimensionKey);
            if (assignment != null) {
                return assignment;
            }
        }
        if (dimensionKey != null && dimensionKey.equals(dataScopeKey) && dataScopeIds != null) {
            return new DataScopeAssignment(DataScopeLevel.CUSTOM, dataScopeIds);
        }
        return null;
    }
}
