package com.cornerstone.module.education.config;

import com.cornerstone.core.auth.scope.DataScopeLevel;
import com.cornerstone.core.system.template.JobTemplateContributor;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * 教培业务的内置岗位模板。
 *
 * <p>模板只引用稳定的页面菜单编码与页面功能业务键，由底座启动引导器按编码幂等写入；
 * 模板里的人员可见范围统一用班级维度的「本人任教班级」（{@code RELATED}），
 * 具体口径由 {@code ClassRoleDataScopeExpander} 一处维护（主讲、助教、代课有效任课关系都算）。</p>
 */
@Component("educationJobTemplateContributor")
public class EducationJobTemplateContributor implements JobTemplateContributor {

    private static final String CLASS = "CLASS";

    @Override
    public List<JobTemplateSeed> templates() {
        return List.of(
            new JobTemplateSeed(
                "teacher",
                "授课教师",
                "适合主讲、助教、代课老师：只能看到本人任教班级的课表、点名、班级与学员名册；"
                    + "换班或新增任课关系后立即生效，无需重新登录",
                10,
                List.of(
                    "education_timetable",
                    "education_execution",
                    "education_classes",
                    "education_class_roster",
                    "education_students",
                    "announcement_center",
                    "message_stream",
                    "message_subscriptions"
                ),
                List.of(
                    "attendance-save",
                    "lesson-complete",
                    "lesson-reschedule",
                    "lesson-cancel",
                    "lesson-makeup",
                    "roster-create",
                    "roster-remove",
                    "message_self_write"
                ),
                List.of(new JobTemplateScopeSeed(CLASS, DataScopeLevel.RELATED))
            ),
            new JobTemplateSeed(
                "class_advisor",
                "班主任",
                "带班老师：在授课教师基础上可维护本人任教班级的名册与学员资料、查看点名总览；"
                    + "只能看到本人任教班级的数据",
                20,
                List.of(
                    "education_timetable",
                    "education_execution",
                    "education_attendance_overview",
                    "education_classes",
                    "education_class_roster",
                    "education_students",
                    "announcement_center",
                    "message_stream",
                    "message_subscriptions"
                ),
                List.of(
                    "attendance-save",
                    "attendance-overview-mark",
                    "lesson-complete",
                    "lesson-reschedule",
                    "lesson-cancel",
                    "lesson-makeup",
                    "class-edit",
                    "class-teacher-create",
                    "class-teacher-edit",
                    "class-teacher-delete",
                    "roster-create",
                    "roster-remove",
                    "student-edit",
                    "student-parent-write",
                    "message_self_write"
                ),
                List.of(new JobTemplateScopeSeed(CLASS, DataScopeLevel.RELATED))
            ),
            new JobTemplateSeed(
                "academic_affairs",
                "教务管理",
                "教务老师：可查看全部班级，维护排课、课次、点名、班级、学员、教师档案与教学资源",
                30,
                List.of(
                    "education_scheduling",
                    "education_timetable",
                    "education_execution",
                    "education_attendance_overview",
                    "education_completeness",
                    "education_classes",
                    "education_class_roster",
                    "education_students",
                    "education_teachers",
                    "education_courses",
                    "education_class_types",
                    "announcement_center",
                    "message_stream",
                    "message_subscriptions"
                ),
                List.of(
                    "schedule-plan-create",
                    "schedule-plan-edit",
                    "schedule-plan-delete",
                    "schedule-rule-create",
                    "schedule-rule-edit",
                    "schedule-rule-delete",
                    "schedule-calendar-edit",
                    "schedule-lesson-create",
                    "schedule-lesson-edit",
                    "schedule-lesson-delete",
                    "schedule-auto-fill",
                    "attendance-save",
                    "attendance-manage",
                    "attendance-overview-mark",
                    "lesson-complete",
                    "lesson-reschedule",
                    "lesson-cancel",
                    "lesson-makeup",
                    "class-create",
                    "class-edit",
                    "class-delete",
                    "class-teacher-create",
                    "class-teacher-edit",
                    "class-teacher-delete",
                    "class-primary-teacher-set",
                    "roster-create",
                    "roster-remove",
                    "student-create",
                    "student-edit",
                    "student-delete",
                    "student-parent-write",
                    "teacher-create",
                    "teacher-edit",
                    "teacher-delete",
                    "teacher-import",
                    "teacher-export",
                    "teacher-account-link",
                    "course-create",
                    "course-edit",
                    "course-delete",
                    "course-category-create",
                    "course-category-edit",
                    "course-category-delete",
                    "class-type-create",
                    "class-type-edit",
                    "class-type-delete",
                    "announcement-create",
                    "announcement-edit",
                    "announcement-delete",
                    "announcement-publish",
                    "announcement-recall",
                    "message_self_write"
                ),
                List.of(new JobTemplateScopeSeed(CLASS, DataScopeLevel.ALL))
            ),
            new JobTemplateSeed(
                "finance",
                "财务收费",
                "收费财务：可查看全部班级，维护收费台账、收款记录、收费项目与价目",
                40,
                List.of(
                    "education_fee_ledger",
                    "education_fee_items"
                ),
                List.of(
                    "fee-ledger-create",
                    "fee-ledger-edit",
                    "fee-ledger-delete",
                    "fee-ledger-generate",
                    "fee-payment-create",
                    "fee-payment-edit",
                    "fee-payment-delete",
                    "fee-monthly-override",
                    "fee-monthly-revert",
                    "fee-attendance-sync",
                    "fee-attendance-override",
                    "fee-attendance-revert",
                    "fee-ledger-recalculate",
                    "fee-ledger-resolve-prices",
                    "fee-item-create",
                    "fee-item-edit",
                    "fee-item-delete",
                    "fee-price-create",
                    "fee-price-edit",
                    "fee-price-delete"
                ),
                List.of(new JobTemplateScopeSeed(CLASS, DataScopeLevel.ALL))
            )
        );
    }
}
