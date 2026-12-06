package com.cornerstone.core.auth.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.common.model.BaseEntity;
import com.cornerstone.core.common.model.QueryField;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_user_account")
public class UserAccountEntity extends BaseEntity {

    private Long institutionId;

    /** 所属部门ID；null = 未分配。部门表的机构必须与 institutionId 一致。 */
    private Long departmentId;

    @QueryField(preset = QueryField.OpsPreset.TEXT, keyword = true,
        defaultSort = QueryField.SortOrder.ASC)
    private String username;

    private String passwordHash;

    @QueryField(preset = QueryField.OpsPreset.KEYWORD, keyword = true)


    private String displayName;

    @QueryField(preset = QueryField.OpsPreset.KEYWORD, keyword = true)
    private String phone;

    @QueryField(preset = QueryField.OpsPreset.ENUM)
    private String status;

    @QueryField(preset = QueryField.OpsPreset.EXACT)
    private Boolean passwordResetRequired;

    private LocalDateTime passwordUpdatedAt;
    private Boolean forceChangePassword;

    @QueryField(preset = QueryField.OpsPreset.RANGE)
    private LocalDateTime lastLoginAt;

    @Schema(description = "注册来源(ADMIN=后台创建,WECHAT_MINIAPP=小程序自助注册)",
            allowableValues = {"ADMIN", "WECHAT_MINIAPP"})
    private String registerSource;

    @Schema(description = "备注")
    @QueryField(preset = QueryField.OpsPreset.KEYWORD)
    private String remark;

    @Schema(description = "头像文件ID(sys_file.id,NULL=未设置头像)")
    private Long avatarFileId;
}
