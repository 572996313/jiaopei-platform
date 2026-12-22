package com.cornerstone.module.education.support;

import com.cornerstone.core.auth.scope.DataScopeBinding;
import com.cornerstone.core.auth.scope.DataScopeColumnMode;
import com.cornerstone.core.auth.scope.DataScopeResource;
import com.cornerstone.core.auth.scope.DataScopeResourceContributor;
import com.cornerstone.core.tenant.service.support.OrgScopeGuard;
import com.cornerstone.module.organization.service.support.CampusScopeGuard;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * 教务模块的数据范围资源声明。
 *
 * <p>只登记有直接归属列的表；学员、考勤、台账等经名册或班级推导的表继续走显式守卫，
 * 不在这里用直接列伪装。资源键使用真实表名，字段映射是 schema 事实。</p>
 */
@Component("educationDataScopeResourceContributor")
public class EducationDataScopeResourceContributor implements DataScopeResourceContributor {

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

    @Override
    public List<DataScopeResource> resources() {
        return List.of(
            new DataScopeResource(TEACHER, "教师档案", List.of(
                new DataScopeBinding(CampusScopeGuard.DIMENSION_KEY, "campus_id",
                    DataScopeColumnMode.INCLUDING_NULL),
                new DataScopeBinding(OrgScopeGuard.DIMENSION_KEY, "institution_id",
                    DataScopeColumnMode.DIRECT)
            )),
            new DataScopeResource(TEACHING_CLASS, "班级档案", List.of(
                new DataScopeBinding(CampusScopeGuard.DIMENSION_KEY, "campus_id",
                    DataScopeColumnMode.DIRECT),
                new DataScopeBinding(ClassScopeGuard.DIMENSION_KEY, "id",
                    DataScopeColumnMode.DIRECT),
                new DataScopeBinding(OrgScopeGuard.DIMENSION_KEY, "institution_id",
                    DataScopeColumnMode.DIRECT)
            )),
            new DataScopeResource(FEE_PRICE, "收费价目", List.of(
                new DataScopeBinding(CampusScopeGuard.DIMENSION_KEY, "campus_id",
                    DataScopeColumnMode.WITH_ALL_SENTINEL, 0L),
                new DataScopeBinding(ClassScopeGuard.DIMENSION_KEY, "class_id",
                    DataScopeColumnMode.WITH_ALL_SENTINEL, 0L),
                new DataScopeBinding(OrgScopeGuard.DIMENSION_KEY, "institution_id",
                    DataScopeColumnMode.DIRECT)
            )),
            new DataScopeResource(FEE_LEDGER, "收费台账", List.of(
                new DataScopeBinding(CampusScopeGuard.DIMENSION_KEY, "campus_id",
                    DataScopeColumnMode.DIRECT),
                new DataScopeBinding(ClassScopeGuard.DIMENSION_KEY, "class_id",
                    DataScopeColumnMode.DIRECT),
                new DataScopeBinding(OrgScopeGuard.DIMENSION_KEY, "institution_id",
                    DataScopeColumnMode.DIRECT)
            )),
            new DataScopeResource(SCHOOL_CALENDAR_DAY, "校区日历", List.of(
                new DataScopeBinding(CampusScopeGuard.DIMENSION_KEY, "campus_id",
                    DataScopeColumnMode.WITH_ALL_SENTINEL, 0L),
                new DataScopeBinding(OrgScopeGuard.DIMENSION_KEY, "institution_id",
                    DataScopeColumnMode.DIRECT)
            )),
            new DataScopeResource(SCHEDULE_PLAN, "排课计划", List.of(
                new DataScopeBinding(CampusScopeGuard.DIMENSION_KEY, "campus_id",
                    DataScopeColumnMode.DIRECT),
                new DataScopeBinding(ClassScopeGuard.DIMENSION_KEY, "class_id",
                    DataScopeColumnMode.DIRECT),
                new DataScopeBinding(OrgScopeGuard.DIMENSION_KEY, "institution_id",
                    DataScopeColumnMode.DIRECT)
            )),
            new DataScopeResource(SCHEDULE_LESSON, "课次", List.of(
                new DataScopeBinding(CampusScopeGuard.DIMENSION_KEY, "campus_id",
                    DataScopeColumnMode.DIRECT),
                new DataScopeBinding(ClassScopeGuard.DIMENSION_KEY, "class_id",
                    DataScopeColumnMode.DIRECT),
                new DataScopeBinding(OrgScopeGuard.DIMENSION_KEY, "institution_id",
                    DataScopeColumnMode.DIRECT)
            )),
            new DataScopeResource(SCHEDULE_AUTO_BATCH, "自动排课批次", List.of(
                new DataScopeBinding(CampusScopeGuard.DIMENSION_KEY, "campus_id",
                    DataScopeColumnMode.DIRECT),
                new DataScopeBinding(OrgScopeGuard.DIMENSION_KEY, "institution_id",
                    DataScopeColumnMode.DIRECT)
            )),
            new DataScopeResource(CLASS_CHANGE_NOTICE, "班级异动通知", List.of(
                new DataScopeBinding(CampusScopeGuard.DIMENSION_KEY, "campus_id",
                    DataScopeColumnMode.INCLUDING_NULL),
                new DataScopeBinding(ClassScopeGuard.DIMENSION_KEY, "class_id",
                    DataScopeColumnMode.DIRECT),
                new DataScopeBinding(OrgScopeGuard.DIMENSION_KEY, "institution_id",
                    DataScopeColumnMode.DIRECT)
            ))
        );
    }
}
