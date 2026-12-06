package com.cornerstone.core.auth.domain;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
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

    /** 数据范围方案编码；null=按端默认方案（见 RoleDataScopeSchemeService）。
     *  必须 ALWAYS 更新：清空方案要真的写回 NULL，默认的 NOT_NULL 策略会跳过它。 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String dataScopeScheme;
}
