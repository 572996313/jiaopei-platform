package com.cornerstone.module.education.support;

/**
 * 教务模块的数据范围资源键常量。
 *
 * <p>只登记有直接归属列的表；学员、考勤、台账等经名册或班级推导的表继续走显式守卫。
 * 资源到维度、列与收窄方式的绑定统一在「数据范围配置」页面维护（默认值由迁移脚本初始化），
 * 代码只保留资源键常量供注解与显式入口引用。</p>
 */
public final class EducationDataScopeResources {

    /** 教师档案：campus_id 可空（NULL=机构通用），机构列用于组织维度。 */
    public static final String TEACHER = "jp_teacher";
    /** 班级档案：校区列 + 主键即班级归属 + 机构列。 */
    public static final String TEACHING_CLASS = "jp_class";
    /** 收费价目：校区/班级列以 0 表示全校区/全班级通用。 */
    public static final String FEE_PRICE = "jp_fee_price";
    /** 收费台账：机构 + 校区 + 班级三层直接列。 */
    public static final String FEE_LEDGER = "jp_fee_ledger";
    /** 校区日历：campus_id=0 表示全校区停排日。 */
    public static final String SCHOOL_CALENDAR_DAY = "jp_school_calendar_day";
    /** 排课计划：校区列 + 班级列 + 机构列。 */
    public static final String SCHEDULE_PLAN = "jp_schedule_plan";
    /** 课次：校区列 + 班级列 + 机构列。 */
    public static final String SCHEDULE_LESSON = "schedule_lesson";
    /** 自动排课批次：按校区收窄；班级受限角色在业务层直接不展示。 */
    public static final String SCHEDULE_AUTO_BATCH = "jp_schedule_auto_batch";
    /** 班级异动通知：校区可空（未带校区的历史行按机构通用），班级列非空。 */
    public static final String CLASS_CHANGE_NOTICE = "jp_class_change_notice";

    private EducationDataScopeResources() {
    }
}
