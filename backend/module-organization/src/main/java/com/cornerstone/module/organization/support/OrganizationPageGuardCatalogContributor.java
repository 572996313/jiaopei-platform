package com.cornerstone.module.organization.support;

import com.cornerstone.core.system.insight.PageGuardCatalogContributor;
import com.cornerstone.core.system.insight.PageGuardEntry;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * 组织与场地页面的数据范围收窄登记：权限洞察（页面权限档案 / 权限解释器）的事实源。
 */
@Component("organizationPageGuardCatalogContributor")
public class OrganizationPageGuardCatalogContributor implements PageGuardCatalogContributor {

    private static final String CAMPUS = "CAMPUS";

    @Override
    public List<PageGuardEntry> entries() {
        return List.of(
            new PageGuardEntry("organization_campus", Set.of(CAMPUS),
                "校区列表按校区维度收窄；学期列表暂未接守卫（已知缺口）"),
            new PageGuardEntry("organization_classrooms", Set.of(CAMPUS),
                "教室按校区维度收窄"),
            new PageGuardEntry("organization_time_slots", Set.of(CAMPUS),
                "时段模板按校区收窄，NULL 视为机构通用可见但不可写"),
            new PageGuardEntry("organization_time_slot_list", Set.of(CAMPUS),
                "节次明细按校区收窄，NULL 视为机构通用可见但不可写")
        );
    }
}
