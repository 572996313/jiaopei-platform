package com.cornerstone.module.education.domain.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.common.model.BaseEntity;
import com.cornerstone.core.common.model.QueryField;
import com.cornerstone.core.common.security.SensitiveField;
import com.cornerstone.core.common.security.SensitiveStringTypeHandler;
import com.cornerstone.core.common.security.SensitiveType;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "jp_student", autoResultMap = true)
@Schema(description = "学员")
public class StudentEntity extends BaseEntity {

    /** 机构范围由具名参数与守卫决定，不注册为可查字段，客户端无权指定 */
    @Schema(description = "机构ID(多租户隔离)")
    private Long institutionId;

    @Schema(description = "归属用户ID(学生端账号绑定自己时写入,一个账号唯一归属一个档案)")
    private Long userId;

    @Schema(description = "学员编号")
    @QueryField(preset = QueryField.OpsPreset.TEXT, keyword = true)
    private String studentNo;

    @Schema(description = "学员姓名")
    @QueryField(preset = QueryField.OpsPreset.TEXT, keyword = true)
    private String studentName;

    @Schema(description = "性别(MALE=男,FEMALE=女,UNKNOWN=未知)", allowableValues = {"MALE", "FEMALE", "UNKNOWN"})
    @QueryField(preset = QueryField.OpsPreset.ENUM)
    private String gender;

    // 这三列都可以被清空(updateById 默认跳过 null,不加 ALWAYS 就清不掉),且写入方都是先查全量实体再落库
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    @Schema(description = "出生日期")
    @QueryField(preset = QueryField.OpsPreset.EXACT)
    private LocalDate birthday;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    @Schema(description = "监护人姓名")
    @QueryField(preset = QueryField.OpsPreset.KEYWORD)
    private String guardianName;

    @TableField(updateStrategy = FieldStrategy.ALWAYS, value = "guardian_phone",
        typeHandler = SensitiveStringTypeHandler.class)
    @Schema(description = "监护人联系电话(加密存储,支持模糊搜索)")
    @QueryField(preset = QueryField.OpsPreset.KEYWORD, keyword = true)
    @SensitiveField(type = SensitiveType.PHONE, storage = SensitiveField.Storage.ENCRYPT,
        display = SensitiveField.Display.PLAIN, fuzzySearch = true)
    private String guardianPhone;

    @JsonIgnore
    @QueryField(ignore = true)
    @TableField(value = "guardian_phone_search", updateStrategy = FieldStrategy.ALWAYS, fill = FieldFill.INSERT_UPDATE)
    private String guardianPhoneSearch;

    @Schema(description = "学员状态字典(student_status:studying=在读,suspended=停课,graduated=已结业,withdrawn=已退学)", allowableValues = {"studying", "suspended", "graduated", "withdrawn"})
    @QueryField(preset = QueryField.OpsPreset.ENUM)
    private String status;

    @Schema(description = "入学日期")
    @QueryField(preset = QueryField.OpsPreset.RANGE)
    private LocalDate enrolledAt;

    @Schema(description = "备注")
    @QueryField(preset = QueryField.OpsPreset.KEYWORD)
    private String remark;
}
