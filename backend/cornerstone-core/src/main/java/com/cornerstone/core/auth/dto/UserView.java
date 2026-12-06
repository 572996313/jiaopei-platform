package com.cornerstone.core.auth.dto;

import java.time.LocalDateTime;
import java.util.List;

public record UserView(
    Long id,
    Long institutionId,
    Long departmentId,
    String username,
    String displayName,
    String phone,
    String status,
    Boolean passwordResetRequired,
    LocalDateTime lastLoginAt,
    String remark,
    List<Long> roleIds,
    List<String> roleCodes,
    /** 所属部门名称；未挂部门时为 null，供列表直接展示，免去前端再查一次 */
    String departmentName
) {
}
