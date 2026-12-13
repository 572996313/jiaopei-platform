package com.cornerstone.core.tenant.dto;

import java.util.List;

/**
 * 部门树节点。children 为空表示叶子。
 */
public record DepartmentTreeNodeView(
    Long id,
    Long institutionId,
    Long parentId,
    String deptCode,
    String deptName,
    String deptPath,
    Integer deptLevel,
    Long leaderUserId,
    /**
     * 负责人展示名：优先 displayName，为空退回 username，两者都取不到时给「用户 #{id}」。
     * 服务端批量补齐，列表可直接按文本列展示，不必再按 id 反查用户。
     */
    String leaderName,
    Integer sortNo,
    String status,
    String remark,
    List<DepartmentTreeNodeView> children
) {
}
