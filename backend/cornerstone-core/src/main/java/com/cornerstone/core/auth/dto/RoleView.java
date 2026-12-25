package com.cornerstone.core.auth.dto;

public record RoleView(
    Long id,
    String roleCode,
    String roleName,
    String status,
    String remark,
    /** 数据范围方案编码；null=按端默认方案 */
    String dataScopeScheme
) {
}
