package com.cornerstone.core.tenant.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 部门负责人下拉选项。id 对应 sys_user_account.id，displayName 为展示名
 * （displayName 为空退回 username）。数据源 department-leaders 的
 * valueKey/labelKey 分别取 id/displayName。
 */
@Schema(description = "部门负责人下拉选项")
public record DepartmentLeaderOptionView(
    @Schema(description = "用户ID") Long id,
    @Schema(description = "展示名：displayName 优先，为空退回 username") String displayName
) {
}
