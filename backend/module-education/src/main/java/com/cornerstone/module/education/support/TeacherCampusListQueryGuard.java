package com.cornerstone.module.education.support;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.cornerstone.core.common.web.ExternalIdParser;
import com.cornerstone.core.system.list.ListQueryContext;
import com.cornerstone.core.system.list.ListQueryGuard;
import com.cornerstone.module.organization.service.support.CampusScopeGuard;
import org.springframework.stereotype.Component;

/**
 * 教师通用列表的前置校验 hook（配置键 TEACHER_CAMPUS_GUARD）。
 *
 * <p>保持原教师列表的校区语义：campusId 是被动等值筛选（传了才收窄），受限角色的校区
 * 白名单照旧校验；不传时整机构范围（含未分配校区的机构通用教师），机构维度由配置里的
 * ORG_SCOPE 固定过滤先行收窄。与节次守卫不同：教师旧接口对校区不做存在性/机构归属
 * 校验，传了不存在的校区只会得到空结果，这里保持一致不收紧。</p>
 */
@Component
public class TeacherCampusListQueryGuard implements ListQueryGuard {

    public static final String KEY = "TEACHER_CAMPUS_GUARD";

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public boolean apply(ListQueryContext context) {
        Long campusId = ExternalIdParser.parseOptional(context.param("campusId"), "campusId");
        if (campusId == null) {
            return true;
        }
        CampusScopeGuard.assertCampus(campusId, "教师");
        context.wrapper().eq(context.definition().column("campusId"), campusId);
        return true;
    }
}
