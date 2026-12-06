package com.cornerstone.core.auth.dto;

import java.util.List;

public record RoleView(
    Long id,
    String roleCode,
    String roleName,
    List<String> permissionCodes,
    String status,
    String remark,
    /** 数据范围方案编码；null=按端默认方案 */
    String dataScopeScheme
) {
}
