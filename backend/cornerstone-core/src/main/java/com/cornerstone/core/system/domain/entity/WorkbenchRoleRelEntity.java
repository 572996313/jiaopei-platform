package com.cornerstone.core.system.domain.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.common.model.BaseEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 工作台与角色的绑定关系：一个角色可绑定多个工作台，按 sort_no 排优先级。
 * 解析在请求期实时查库，不写进登录快照，改绑无需重登。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_workbench_role_rel")
@Schema(description = "工作台与角色绑定")
public class WorkbenchRoleRelEntity extends BaseEntity {

    @Schema(description = "工作台ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long workbenchId;

    @Schema(description = "角色ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long roleId;

    @Schema(description = "优先级排序号(小的在前)")
    private Integer sortNo;
}
