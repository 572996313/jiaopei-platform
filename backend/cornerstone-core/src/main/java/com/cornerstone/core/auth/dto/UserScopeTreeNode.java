package com.cornerstone.core.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 用户管理左树的平铺节点行。
 *
 * <p>机构与部门两套 ID 空间合成一棵树，{@link #id} 是字符串复合键
 * （inst:{id} / dept:{id} / unassigned:{id}），既是前端 el-tree 的 node-key，
 * 也是分页接口 {@code scopeKey} 参数的原样回传值——选中哪个节点就传哪个键，
 * 服务端解析成对应收窄。{@code parentId} 指向复合键父节点，「未分配部门」是
 * 后端合成的虚拟行，前端不做任何特判。</p>
 */
@Schema(description = "用户范围树节点(机构+部门合成)")
public record UserScopeTreeNode(
    @Schema(description = "复合节点键:inst:{id}/dept:{id}/unassigned:{instId}") String id,
    @Schema(description = "父节点复合键;顶级组织为 null") String parentId,
    @Schema(description = "节点显示名") String label,
    @Schema(description = "节点类型:institution=组织,department=部门,unassigned=未分配部门") String nodeType,
    @Schema(description = "节点所属机构 ID;新建用户的默认归属取它") String institutionId
) {
    public static final String TYPE_INSTITUTION = "institution";
    public static final String TYPE_DEPARTMENT = "department";
    public static final String TYPE_UNASSIGNED = "unassigned";

    public static String institutionKey(Long id) {
        return "inst:" + id;
    }

    public static String departmentKey(Long id) {
        return "dept:" + id;
    }

    public static String unassignedKey(Long institutionId) {
        return "unassigned:" + institutionId;
    }
}
