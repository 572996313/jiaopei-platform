package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "列表配置被菜单引用的详情(引用关系从菜单 props_json 现场派生,不维护登记表)")
public record ListConfigReferenceView(
    @Schema(description = "引用方菜单ID") Long menuId,
    @Schema(description = "菜单编码") String menuCode,
    @Schema(description = "菜单名称") String menuName,
    @Schema(description = "前端路由路径") String path,
    @Schema(description = "前端组件注册键(如 tree-list)") String component,
    @Schema(description = "引用本配置的组件参数键:resourceCode=主列表 / treeResourceCode=左树列表,其它键原样返回")
    List<String> propKeys
) {
}
