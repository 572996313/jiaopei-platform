package com.cornerstone.core.system.domain.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.common.model.BaseEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 通用表单配置：把详情、审批、跨资源编辑等多张表单收敛为全局可复用的配置资产。
 * 列表动作通过 actions_json[].formKey 引用，运行时按 key 读取并渲染。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_form_config")
@Schema(description = "通用表单配置")
public class FormConfigEntity extends BaseEntity {

    @Schema(description = "表单唯一键，形如 资源:用途", requiredMode = Schema.RequiredMode.REQUIRED)
    private String formKey;

    @Schema(description = "表单名称", requiredMode = Schema.RequiredMode.REQUIRED)
    private String formName;

    @Schema(description = "分组名，用于管理页归类")
    private String groupName;

    @Schema(description = "所属资源编码，跨资源表单可为空")
    private String resourceCode;

    @Schema(description = "表单模式 create/edit/view/action", requiredMode = Schema.RequiredMode.REQUIRED)
    private String mode;

    @Schema(description = "容器 dialog/drawer", requiredMode = Schema.RequiredMode.REQUIRED)
    private String container;

    @Schema(description = "表单配置 JSON", requiredMode = Schema.RequiredMode.REQUIRED)
    private String configJson;

    @Schema(description = "提交按钮权限码，仅用于前端隐藏")
    private String submitPermission;

    @Schema(description = "提交按钮所需页面功能键(逗号分隔,任一命中即可见)")
    private String submitFeatureKeys;

    @Schema(description = "状态 active/disabled", requiredMode = Schema.RequiredMode.REQUIRED)
    private String status;

    @Schema(description = "排序号")
    private Integer sortNo;

    @Schema(description = "乐观锁版本号")
    private Integer version;

    @Schema(description = "备注")
    private String remark;
}
