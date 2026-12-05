package com.cornerstone.core.auth.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.common.model.BaseEntity;
import com.cornerstone.core.common.model.QueryField;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_role")
public class RoleEntity extends BaseEntity {

    @QueryField(preset = QueryField.OpsPreset.TEXT, keyword = true,
        defaultSort = QueryField.SortOrder.ASC)
    private String roleCode;

    @QueryField(preset = QueryField.OpsPreset.KEYWORD, keyword = true)
    private String roleName;

    private String permissionCodes;

    @QueryField(preset = QueryField.OpsPreset.ENUM)
    private String status;

    @QueryField(preset = QueryField.OpsPreset.KEYWORD)
    private String remark;
}
