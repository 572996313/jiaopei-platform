package com.cornerstone.core.auth.scope;

/**
 * 授权界面上一个维度的可选档位。
 *
 * @param code          档位标识，见 {@link DataScopeLevel}
 * @param label         档位中文名（维度可覆写，如校区维度的「全部校区」）
 * @param requiresValues 选中后是否必须再选节点
 */
public record RoleDataScopeLevel(String code, String label, Boolean requiresValues) {
}
