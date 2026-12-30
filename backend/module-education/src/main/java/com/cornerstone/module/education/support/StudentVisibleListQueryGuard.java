package com.cornerstone.module.education.support;

import com.cornerstone.core.system.list.ListQueryContext;
import com.cornerstone.core.system.list.ListQueryGuard;
import org.springframework.stereotype.Component;

/**
 * 学员通用列表的前置校验 hook（配置键 STUDENT_VISIBLE_GUARD）。
 *
 * <p>保持原学员分页接口的可见性语义：学员没有 campus_id，受限角色的可见范围
 * 经班级名册子查询收窄（校区允许的班级 ∩ 班级白名单，任一维度未配置则不参与）。
 * 机构维度由配置里的 ORG_SCOPE 固定过滤先行收窄。</p>
 */
@Component
public class StudentVisibleListQueryGuard implements ListQueryGuard {

    public static final String KEY = "STUDENT_VISIBLE_GUARD";

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public boolean apply(ListQueryContext context) {
        EducationCampusScopeSupport.applyStudentVisible(context.wrapper());
        return true;
    }
}
