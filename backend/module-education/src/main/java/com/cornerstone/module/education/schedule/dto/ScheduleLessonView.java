package com.cornerstone.module.education.schedule.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

@Schema(description = "排课课次视图")
public record ScheduleLessonView(
    @Schema(description = "课次ID")
    Long id,
    @Schema(description = "机构ID")
    Long institutionId,
    @Schema(description = "校区ID")
    Long campusId,
    @Schema(description = "学期ID")
    Long termId,
    @Schema(description = "班级ID")
    Long classId,
    @Schema(description = "班级名称(按 classId 回带,列表不再需要宿主映射)")
    String className,
    @Schema(description = "班级编码")
    String classCode,
    @Schema(description = "教室ID")
    Long classroomId,
    @Schema(description = "教室名称")
    String classroomName,
    @Schema(description = "时段ID")
    Long timeSlotId,
    @Schema(description = "时段名称")
    String timeSlotName,
    @Schema(description = "来源排课计划ID(手工排课为空)")
    Long planId,
    @Schema(description = "上课日期")
    LocalDate lessonDate,
    @Schema(description = "星期(1=周一,7=周日)")
    Integer lessonWeekday,
    @Schema(description = "开始时间")
    LocalTime startTime,
    @Schema(description = "结束时间")
    LocalTime endTime,
    @Schema(description = "课次标题")
    String lessonTitle,
    @Schema(description = "课次状态(scheduled=已排课,rescheduled=已调课,cancelled=已停课,makeup=已补课,completed=已结课)", allowableValues = {"scheduled", "rescheduled", "cancelled", "makeup", "completed"})
    String lessonStatus,
    @Schema(description = "变更类型(cancelled_makeup=停课补课)", allowableValues = {"cancelled_makeup"})
    String changeType,
    @Schema(description = "关联课次ID")
    Long relatedLessonId,
    @Schema(description = "关联课次的上课日期(停课补课行的原课信息,列表直接读行数据)")
    LocalDate relatedLessonDate,
    @Schema(description = "关联课次的班级ID")
    Long relatedClassId,
    @Schema(description = "关联课次的班级名称")
    String relatedClassName,
    @Schema(description = "是否有待处理的补课")
    Boolean pendingMakeup,
    @Schema(description = "授课教师ID列表")
    List<Long> teacherIds,
    @Schema(description = "授课教师姓名列表,与 teacherIds 顺序一一对应;教师已删除时对应位置为空")
    List<String> teacherNames,
    @Schema(description = "备注")
    String remark,
    @Schema(description = "命中的禁排规则说明；课次早于规则建立时也会在这里显形，为空表示无冲突")
    List<String> ruleConflictMessages
) {
}
