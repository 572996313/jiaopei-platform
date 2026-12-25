package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

@Schema(description = "通用表单配置视图")
public record FormConfigView(
    @Schema(description = "主键") Long id,
    @Schema(description = "表单唯一键，形如 资源:用途") String formKey,
    @Schema(description = "表单名称") String formName,
    @Schema(description = "分组名，用于管理页归类") String groupName,
    @Schema(description = "所属资源编码，跨资源表单可为空") String resourceCode,
    @Schema(description = "由 resourceCode 反查到的菜单编码，供管理页按菜单归类；未挂菜单时为空")
    String menuCode,
    @Schema(description = "表单模式 create/edit/view/action") String mode,
    @Schema(description = "容器 dialog/drawer") String container,
    @Schema(description = "表单配置 JSON") String configJson,
    @Schema(description = "提交按钮权限码，仅用于前端隐藏") String submitPermission,
    @Schema(description = "提交按钮所需页面功能键(逗号分隔,任一命中即可见)") String submitFeatureKeys,
    @Schema(description = "状态 active/disabled") String status,
    @Schema(description = "排序号") Integer sortNo,
    @Schema(description = "乐观锁版本号") Integer version,
    @Schema(description = "备注") String remark,
    @Schema(description = "创建时间") LocalDateTime createdAt,
    @Schema(description = "更新时间") LocalDateTime updatedAt
) {
}
