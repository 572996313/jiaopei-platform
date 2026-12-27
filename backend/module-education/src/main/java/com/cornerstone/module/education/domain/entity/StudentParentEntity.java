package com.cornerstone.module.education.domain.entity;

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
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "jp_student_parent", autoResultMap = true)
@Schema(description = "学员家长关系")
public class StudentParentEntity extends BaseEntity {

    /** 机构范围由具名参数与守卫决定，不注册为可查字段，客户端无权指定 */
    @Schema(description = "机构ID(多租户隔离)")
    private Long institutionId;

    /** 学员是精确外键，也是默认排序首列；列表上展示的是学员姓名 */
    @Schema(description = "学员ID")
    @QueryField(preset = QueryField.OpsPreset.EXACT)
    private Long studentId;

    @Schema(description = "家长姓名")
    @QueryField(preset = QueryField.OpsPreset.TEXT)
    private String parentName;

    @Schema(description = "家长关系字典(parent_relation:mother=母亲,father=父亲,guardian=监护人,relative=其他亲属)")
    @QueryField(preset = QueryField.OpsPreset.ENUM)
    private String relationType;

    @Schema(description = "家长联系电话(加密存储,支持模糊搜索)")
    @QueryField(preset = QueryField.OpsPreset.KEYWORD)
    @SensitiveField(type = SensitiveType.PHONE, storage = SensitiveField.Storage.ENCRYPT,
        display = SensitiveField.Display.PLAIN, fuzzySearch = true)
    @TableField(value = "parent_phone", typeHandler = SensitiveStringTypeHandler.class)
    private String parentPhone;

    @JsonIgnore
    @QueryField(ignore = true)
    @TableField(value = "parent_phone_search", fill = FieldFill.INSERT_UPDATE)
    private String parentPhoneSearch;

    @Schema(description = "微信号")
    @QueryField(preset = QueryField.OpsPreset.KEYWORD)
    private String wechatNo;

    @Schema(description = "支付宝绑定电话(加密存储,支持模糊搜索)")
    @SensitiveField(type = SensitiveType.PHONE, storage = SensitiveField.Storage.ENCRYPT,
        display = SensitiveField.Display.PLAIN, fuzzySearch = true)
    @TableField(value = "alipay_phone", typeHandler = SensitiveStringTypeHandler.class)
    private String alipayPhone;

    @JsonIgnore
    @QueryField(ignore = true)
    @TableField(value = "alipay_phone_search", fill = FieldFill.INSERT_UPDATE)
    private String alipayPhoneSearch;

    @Schema(description = "是否主联系人")
    @QueryField(preset = QueryField.OpsPreset.EXACT)
    private Boolean isPrimary;

    @Schema(description = "是否紧急联系人")
    @QueryField(preset = QueryField.OpsPreset.EXACT)
    private Boolean isEmergencyContact;

    @Schema(description = "状态(active=启用,disabled=停用)")
    @QueryField(preset = QueryField.OpsPreset.ENUM)
    private String status;

    @Schema(description = "备注")
    @QueryField(preset = QueryField.OpsPreset.KEYWORD)
    private String remark;
}
