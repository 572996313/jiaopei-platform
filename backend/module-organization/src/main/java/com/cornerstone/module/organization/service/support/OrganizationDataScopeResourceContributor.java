package com.cornerstone.module.organization.service.support;

import com.cornerstone.core.auth.scope.DataScopeBinding;
import com.cornerstone.core.auth.scope.DataScopeColumnMode;
import com.cornerstone.core.auth.scope.DataScopeResource;
import com.cornerstone.core.auth.scope.DataScopeResourceContributor;
import com.cornerstone.core.tenant.service.support.OrgScopeGuard;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * 组织与场地模块的数据范围资源声明。
 *
 * <p>资源键使用表名，字段映射是 schema 事实，不放数据库、不按租户修改。
 * 角色在某个维度上能看哪些行仍由登录快照里的策略决定，这里只回答「维度落在哪一列」。</p>
 */
@Component("organizationDataScopeResourceContributor")
public class OrganizationDataScopeResourceContributor implements DataScopeResourceContributor {

    /** 校区列表/校区选择等共用同一张表。 */
    public static final String CAMPUS = "jp_campus";
    /** 教室按所属校区收窄；表本身没有机构列，机构范围由校区关系保证。 */
    public static final String CLASSROOM = "jp_classroom";
    /** 时段模板的校区列可空，NULL 表示机构级模板。 */
    public static final String TIME_SLOT_TEMPLATE = "jp_time_slot_template";
    /** 节次明细带机构列与可空校区列。 */
    public static final String TIME_SLOT = "jp_time_slot";

    @Override
    public List<DataScopeResource> resources() {
        return List.of(
            new DataScopeResource(CAMPUS, "校区", List.of(
                new DataScopeBinding(CampusScopeGuard.DIMENSION_KEY, "id", DataScopeColumnMode.DIRECT),
                new DataScopeBinding(OrgScopeGuard.DIMENSION_KEY, "institution_id", DataScopeColumnMode.DIRECT)
            )),
            new DataScopeResource(CLASSROOM, "教室", List.of(
                new DataScopeBinding(CampusScopeGuard.DIMENSION_KEY, "campus_id", DataScopeColumnMode.DIRECT)
            )),
            new DataScopeResource(TIME_SLOT_TEMPLATE, "时段模板", List.of(
                new DataScopeBinding(CampusScopeGuard.DIMENSION_KEY, "campus_id", DataScopeColumnMode.INCLUDING_NULL),
                new DataScopeBinding(OrgScopeGuard.DIMENSION_KEY, "institution_id", DataScopeColumnMode.DIRECT)
            )),
            new DataScopeResource(TIME_SLOT, "节次明细", List.of(
                new DataScopeBinding(CampusScopeGuard.DIMENSION_KEY, "campus_id", DataScopeColumnMode.INCLUDING_NULL),
                new DataScopeBinding(OrgScopeGuard.DIMENSION_KEY, "institution_id", DataScopeColumnMode.DIRECT)
            ))
        );
    }
}
