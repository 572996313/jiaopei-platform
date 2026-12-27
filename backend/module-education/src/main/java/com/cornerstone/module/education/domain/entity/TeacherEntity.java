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
@TableName(value = "jp_teacher", autoResultMap = true)
@Schema(description = "教师")
public class TeacherEntity extends BaseEntity {

    /** 机构/校区范围由具名参数与守卫决定，不注册为可查字段，客户端无权指定 */
    @Schema(description = "机构ID(多租户隔离)")
    private Long institutionId;

    @Schema(description = "校区ID")
    private Long campusId;

    @Schema(description = "关联登录账号ID(sys_user_account.id),NULL=尚未开通或未绑定账号")
    private Long userId;

    @Schema(description = "教师编号")
    @QueryField(preset = QueryField.OpsPreset.TEXT, keyword = true)
    private String teacherCode;

    @Schema(description = "教师姓名")
    @QueryField(preset = QueryField.OpsPreset.TEXT, keyword = true)
    private String teacherName;

    @Schema(description = "联系电话(加密存储,支持模糊搜索)")
    @QueryField(preset = QueryField.OpsPreset.KEYWORD, keyword = true)
    @SensitiveField(type = SensitiveType.PHONE, storage = SensitiveField.Storage.ENCRYPT,
        display = SensitiveField.Display.PLAIN, fuzzySearch = true)
    @TableField(value = "phone", typeHandler = SensitiveStringTypeHandler.class)
    private String phone;

    @JsonIgnore
    @QueryField(ignore = true)
    @TableField(value = "phone_search", fill = FieldFill.INSERT_UPDATE)
    private String phoneSearch;

    @Schema(description = "性别字典(gender:male=男,female=女,unknown=未知)", allowableValues = {"male", "female", "unknown"})
    @QueryField(preset = QueryField.OpsPreset.ENUM)
    private String gender;

    @Schema(description = "职称(如 初级/中级/高级)")
    @QueryField(preset = QueryField.OpsPreset.EXACT)
    private String title;

    @Schema(description = "用工类型字典(employment_type:full_time=全职,part_time=兼职,contract=外聘)", allowableValues = {"full_time", "part_time", "contract"})
    @QueryField(preset = QueryField.OpsPreset.ENUM)
    private String employmentType;

    @Schema(description = "周课时上限(排课时超出只提示不拦,空=不限)")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)   // 编辑时留空即取消上限；updateById 默认忽略 null
    private Integer maxWeeklyLessons;

    @Schema(description = "每日授课节数上限(排课时超出只提示不拦,空=不限)")
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Integer maxDailyLessons;

    @Schema(description = "教师状态字典(teacher_status:active=在职,suspended=暂停,left=离职)", allowableValues = {"active", "suspended", "left"})
    @QueryField(preset = QueryField.OpsPreset.ENUM)
    private String status;

    @Schema(description = "入职日期")
    @QueryField(preset = QueryField.OpsPreset.RANGE)
    private LocalDate hiredAt;

    @Schema(description = "备注")
    @QueryField(preset = QueryField.OpsPreset.KEYWORD)
    private String remark;
}
