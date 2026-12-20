package com.cornerstone.core.auth.scope;

/**
 * 授权界面上一个维度的可选档位。
 *
 * @param code           档位标识，见 {@link DataScopeLevel}
 * @param label          档位中文名（维度可覆写，如校区维度的「全部校区」）
 * @param requiresValues 选中后是否必须再选节点
 * @param hint           档位补充说明（展示在单选下方，帮助业务人员理解口径），可为空
 */
public record RoleDataScopeLevel(String code, String label, Boolean requiresValues, String hint) {

    /** 兼容不关心补充说明的调用点。 */
    public RoleDataScopeLevel(String code, String label, Boolean requiresValues) {
        this(code, label, requiresValues, null);
    }
}
