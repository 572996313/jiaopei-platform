package com.cornerstone.core.system.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.common.model.BaseEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 角色与功能的授权关系：登录时汇总到权限快照，接口按功能集合判定。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_role_feature")
@Schema(description = "角色功能授权")
public class SystemRoleFeatureEntity extends BaseEntity {

    @Schema(description = "角色ID")
    private Long roleId;

    @Schema(description = "功能ID")
    private Long featureId;
}