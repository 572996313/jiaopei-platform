package com.cornerstone.module.education.support;

import com.cornerstone.core.system.insight.PageGuardCatalogContributor;
import com.cornerstone.core.system.insight.PageGuardEntry;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * 教培页面的数据范围收窄登记：权限洞察（页面权限档案 / 权限解释器）的事实源。
 *
 * <p>登记口径与各页面主查询里的守卫调用一致；页面改造收窄方式后必须同步改这里，
 * 档案页上登记与实际的漂移由管理员肉眼发现。标注「已知缺口」的页面是盘点时确认
 * 没有接守卫的，补守卫时同步更新登记。</p>
 */
@Component("educationPageGuardCatalogContributor")
public class EducationPageGuardCatalogContributor implements PageGuardCatalogContributor {

    private static final String CAMPUS = "CAMPUS";
    private static final String CLASS = "CLASS";

    @Override
    public List<PageGuardEntry> entries() {
        return List.of(
            new PageGuardEntry("education_students", Set.of(CAMPUS, CLASS),
                "经名册 EXISTS 收窄：校区允许的班级 ∩ 班级白名单；写侧要求学员全部班级都在范围内"),
            new PageGuardEntry("education_classes", Set.of(CAMPUS, CLASS),
                "校区 ∩ 班级白名单双层收窄；新建/导入班级只有不受限角色能做"),
            new PageGuardEntry("education_class_roster", Set.of(CAMPUS, CLASS),
                "班级维度经班级推导；校区维度同样经班级侧求交"),
            new PageGuardEntry("education_scheduling", Set.of(CAMPUS, CLASS),
                "排课计划/课次/规则按校区 ∩ 班级收窄；自动排课只有不受限角色能执行"),
            new PageGuardEntry("education_timetable", Set.of(CAMPUS, CLASS),
                "课次列表按校区 ∩ 班级收窄"),
            new PageGuardEntry("education_execution", Set.of(CAMPUS, CLASS),
                "点名列表经班级推导收窄（表上无机构列，机构隔离隐含在班级侧）"),
            new PageGuardEntry("education_attendance_overview", Set.of(CAMPUS, CLASS),
                "点名汇总按校区 ∩ 班级收窄"),
            new PageGuardEntry("education_completeness", Set.of(CAMPUS, CLASS),
                "完成度报表按排课计划的校区与班级收窄"),
            new PageGuardEntry("education_teachers", Set.of(CAMPUS),
                "教师档案只有校区维度（无班级归属）；campus 为 NULL 表示机构通用，受限角色仍可见但不可写"),
            new PageGuardEntry("education_courses", Set.of(),
                "已知缺口：主查询未接任何数据范围守卫，机构筛选为可选参数，不传读全库"),
            new PageGuardEntry("education_class_types", Set.of(),
                "已知缺口：班型档案未接守卫"),
            new PageGuardEntry("education_fee_ledger", Set.of(CAMPUS, CLASS),
                "三层收口：机构 + 校区 + 班级；导出与列表同一套收窄"),
            new PageGuardEntry("education_fee_items", Set.of(CLASS),
                "价目按班级收窄，0=全班级通用的哨兵价目对受限角色可见但不可维护；收费项目无校区列"),
            new PageGuardEntry("announcement_center", Set.of(CAMPUS, CLASS),
                "全校区公告只有不受班级限制的角色能发布；读取按校区 ∩ 班级求交"),
            new PageGuardEntry("message_stream", Set.of(CAMPUS),
                "校区收窄受系统参数 message.event.campus-scope.enabled 控制，默认关闭（只到机构级）"),
            new PageGuardEntry("message_subscriptions", Set.of(),
                "个人订阅配置，只读写本人（getMine/saveMine），无数据范围维度"),
            new PageGuardEntry("system_message_type", Set.of(),
                "事件目录是全局配置，无机构归属"),
            new PageGuardEntry("system_message_ledger", Set.of(),
                "已知缺口：阅读台账按事件类型全库统计，无机构过滤")
        );
    }
}
