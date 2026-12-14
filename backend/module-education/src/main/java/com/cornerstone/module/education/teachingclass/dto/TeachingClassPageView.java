package com.cornerstone.module.education.teachingclass.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

/**
 * 班级分页列表视图，已回带校区/学期/课程/班型/主讲教师名称。
 *
 * <p>列表页是「一屏多行」，前端不再为每一行反查五张字典表；名称由服务端按当前页
 * 批量回查后拼好。字段与 {@code jp_class} 一一对应，名称字段只在视图里出现。</p>
 */
@Schema(description = "班级分页列表视图(含关联名称)")
public record TeachingClassPageView(
    @Schema(description = "班级 ID") Long id,
    @Schema(description = "机构 ID") Long institutionId,
    @Schema(description = "校区 ID") Long campusId,
    @Schema(description = "校区名称") String campusName,
    @Schema(description = "学期 ID") Long termId,
    @Schema(description = "学期名称") String termName,
    @Schema(description = "课程 ID") Long courseId,
    @Schema(description = "课程名称") String courseName,
    @Schema(description = "班型 ID") Long classTypeId,
    @Schema(description = "班型名称") String classTypeName,
    @Schema(description = "班级编码") String classCode,
    @Schema(description = "班级名称") String className,
    @Schema(description = "主讲教师 ID") Long teacherId,
    @Schema(description = "主讲教师名称") String teacherName,
    @Schema(description = "容量上限") Integer capacityLimit,
    @Schema(description = "当前人数") Integer currentStudents,
    @Schema(description = "每周应上节数") Integer weeklyLessons,
    @Schema(description = "课时目标录入口径(weekly=按周,monthly=按月)") String weeklyLessonsMode,
    @Schema(description = "课时目标录制原值(monthly 时是每月节数)") Integer weeklyLessonsInput,
    @Schema(description = "整班总课时") Integer totalLessons,
    @Schema(description = "状态(planning=规划中,active=启用,inactive=停用,closed=已结课)") String status,
    @Schema(description = "开班日期") LocalDate openedAt,
    @Schema(description = "备注") String remark
) {
}
