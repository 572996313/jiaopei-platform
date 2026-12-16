package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "角色当前的页面、功能与数据范围授权")
public record RoleAuthorizationView(
    @Schema(description = "角色ID") Long roleId,
    @Schema(description = "角色已授权的菜单节点ID(页面、按钮与目录)") List<Long> menuIds,
    @Schema(description = "角色历史预设权限码 CSV；普通授权界面不修改，仅用于展示锁定态")
    List<String> presetPermissionCodes,
    @Schema(description = "各数据范围维度(未装配业务模块或方案不包含时为空)") List<RoleDataScopeView> dataScopes,
    @Schema(description = "角色显式挂的数据范围方案编码；null=按端默认") String dataScopeScheme,
    @Schema(description = "当前生效方案名称") String dataScopeSchemeLabel,
    @Schema(description = "方案说明，原样展示给管理员") String dataScopeSchemeHint,
    @Schema(description = "true=角色未显式挂方案，按端默认解析") Boolean dataScopeSchemeInherited,
    @Schema(description = "角色已授权的页面功能ID") List<Long> featureIds
) {

    /** 兼容不关心方案信息的调用点。 */
    public RoleAuthorizationView(Long roleId, List<Long> menuIds, List<String> presetPermissionCodes,
                                 List<RoleDataScopeView> dataScopes) {
        this(roleId, menuIds, presetPermissionCodes, dataScopes, null, null, null, null, null);
    }

    public RoleAuthorizationView(Long roleId, List<Long> menuIds, List<String> presetPermissionCodes) {
        this(roleId, menuIds, presetPermissionCodes, List.of(), null, null, null, null, null);
    }

    public RoleAuthorizationView(Long roleId, List<Long> menuIds, List<String> presetPermissionCodes,
                                 List<RoleDataScopeView> dataScopes, String dataScopeScheme,
                                 String dataScopeSchemeLabel, String dataScopeSchemeHint,
                                 Boolean dataScopeSchemeInherited) {
        this(roleId, menuIds, presetPermissionCodes, dataScopes, dataScopeScheme,
            dataScopeSchemeLabel, dataScopeSchemeHint, dataScopeSchemeInherited, null);
    }
}
