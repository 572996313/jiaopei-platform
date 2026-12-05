package com.cornerstone.module.education.domain.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.common.model.BaseEntity;
import com.cornerstone.core.common.model.QueryField;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("jp_course")
@Schema(description = "课程")
public class CourseEntity extends BaseEntity {

    /** 机构范围由具名参数决定，不注册为可查字段，客户端无权指定 */
    @Schema(description = "机构ID(多租户隔离)")
    private Long institutionId;

    /** 分类是精确外键：可查可多选，但列表不按它排序（列上展示的是分类名称） */
    @Schema(description = "课程分类ID")
    @QueryField(preset = QueryField.OpsPreset.ENUM, sortable = false)
    private Long categoryId;

    @Schema(description = "课程编码")
    @QueryField(preset = QueryField.OpsPreset.TEXT, keyword = true)
    private String courseCode;

    @Schema(description = "课程名称")
    @QueryField(preset = QueryField.OpsPreset.TEXT, keyword = true)
    private String courseName;

    @Schema(description = "学科名称(如 数学/英语)")
    @QueryField(preset = QueryField.OpsPreset.KEYWORD, keyword = true)
    private String subjectName;

    @Schema(description = "授课方式字典(teaching_method:offline_small_class=线下小班,offline_large_class=线下大班,offline_one_to_one=线下1对1,online_small_class=线上小班,online_large_class=线上大班,online_one_to_one=线上1对1,offline=线下,online=线上,hybrid=混合)", allowableValues = {"offline_small_class", "offline_large_class", "offline_one_to_one", "online_small_class", "online_large_class", "online_one_to_one", "offline", "online", "hybrid"})
    @QueryField(preset = QueryField.OpsPreset.EXACT)
    private String teachingMethod;

    @Schema(description = "状态(active=启用,disabled=停用)")
    @QueryField(preset = QueryField.OpsPreset.ENUM)
    private String status;

    @Schema(description = "备注")
    @QueryField(preset = QueryField.OpsPreset.KEYWORD)
    private String remark;
}
