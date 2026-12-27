package com.cornerstone.core.tenant.service.support;

import com.cornerstone.core.system.insight.PageGuardCatalogContributor;
import com.cornerstone.core.system.insight.PageGuardEntry;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * 部门管理页面的数据范围收窄登记：权限洞察（页面权限档案 / 权限解释器）的事实源。
 *
 * <p>部门列表（通用列表资源 system-departments）按机构等值收窄（前置校验 hook
 * DEPARTMENT_INSTITUTION_GUARD）：请求 institutionId 必须与登录机构相同，空参数回退
 * 登录机构，其他账号越机构查询 403；平台管理员可指定任意机构。收窄用的是机构单点
 * 等值口径，与组织架构页的「本节点及以下」子树口径不同。</p>
 */
@Component
public class DepartmentGuardCatalogContributor implements PageGuardCatalogContributor {

    @Override
    public List<PageGuardEntry> entries() {
        return List.of(
            new PageGuardEntry("system_department", Set.of(OrgScopeGuard.DIMENSION_KEY),
                "部门列表按登录机构等值收窄（institutionId 等值，空参数回退登录机构，"
                    + "通用列表前置校验 DEPARTMENT_INSTITUTION_GUARD）；平台管理员可指定任意机构")
        );
    }
}
