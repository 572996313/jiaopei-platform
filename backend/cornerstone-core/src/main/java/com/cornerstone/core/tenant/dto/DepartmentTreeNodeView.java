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
    Integer sortNo,
    String status,
    String remark,
    List<DepartmentTreeNodeView> children
) {
}
