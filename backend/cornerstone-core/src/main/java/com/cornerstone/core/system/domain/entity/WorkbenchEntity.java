package com.cornerstone.core.system.domain.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.common.model.BaseEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 工作台定义：一组可配置卡片组成的落地工作台。
 * 角色通过 sys_workbench_role_rel 绑定工作台；用户个人布局存 sys_workbench_user_pref。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_workbench")
@Schema(description = "工作台定义")
public class WorkbenchEntity extends BaseEntity {

    @Schema(description = "工作台编码,全局唯一,如 today-education", requiredMode = Schema.RequiredMode.REQUIRED)
    private String workbenchCode;

    @Schema(description = "工作台名称,如 今日工作台", requiredMode = Schema.RequiredMode.REQUIRED)
    private String workbenchName;

    @Schema(description = "工作台说明")
    private String description;

    @Schema(description = "是否默认工作台(无角色绑定时回退到此工作台)")
    private Boolean isDefault;

    @Schema(description = "状态(active=启用,disabled=停用)", allowableValues = {"active", "disabled"})
    private String status;

    @Schema(description = "排序号")
    private Integer sortNo;

    @Schema(description = "备注")
    private String remark;
}
