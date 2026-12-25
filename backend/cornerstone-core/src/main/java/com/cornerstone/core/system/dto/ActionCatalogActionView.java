package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 动作目录里的一个页面动作。
 *
 * <p>{@code grantedByCsv} 表示操作项依赖的旧权限码仍由角色历史 {@code permission_codes} CSV 持有，
 * 过渡期用于提示"撤销时两边都要撤"；页面功能的授予情况在「页面功能」里查看。
 * 2026-12 起不再有承载授权的按钮节点，本视图不再返回节点信息。</p>
 */
@Schema(description = "页面动作：页面下的一个可配置操作")
public record ActionCatalogActionView(
    @Schema(description = "稳定业务键，与列表配置 actions_json 的 action / 页面功能键对齐")
    String actionKey,
    @Schema(description = "客户看到的中文按钮名")
    String label,
    @Schema(description = "一句话说明该按钮会让用户做什么")
    String description,
    @Schema(description = "动作依赖的旧权限码；纯前端动作为空")
    String permissionCode,
    @Schema(description = "是否高危动作(导出/重置密码/注销/批量导入/代点名等)")
    Boolean sensitive,
    @Schema(description = "同页展示顺序")
    Integer sortNo,
    @Schema(description = "是否由角色历史预设权限码 CSV 授予；未按角色查询时为空")
    Boolean grantedByCsv,
    @Schema(description = "配置缺口说明(所属页面不存在等)")
    String gap
) {
}
