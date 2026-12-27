package com.cornerstone.core.auth.domain;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.common.model.BaseEntity;
import com.cornerstone.core.common.model.QueryField;
import com.cornerstone.core.common.security.SensitiveField;
import com.cornerstone.core.common.security.SensitiveStringTypeHandler;
import com.cornerstone.core.common.security.SensitiveType;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "sys_user_account", autoResultMap = true)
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
    @Schema(description = "手机号(加密存储,支持模糊搜索)")
    @SensitiveField(type = SensitiveType.PHONE, storage = SensitiveField.Storage.ENCRYPT,
        display = SensitiveField.Display.PLAIN, fuzzySearch = true)
    @TableField(value = "phone", typeHandler = SensitiveStringTypeHandler.class)
    private String phone;

    @JsonIgnore
    @QueryField(ignore = true)
    @TableField(value = "phone_search", fill = FieldFill.INSERT_UPDATE)
    private String phoneSearch;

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
