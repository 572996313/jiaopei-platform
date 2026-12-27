package com.cornerstone.core.tenant.service.support;

import com.cornerstone.core.system.insight.PageGuardCatalogContributor;
import com.cornerstone.core.system.insight.PageGuardEntry;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * 组织架构页面的数据范围收窄登记：权限洞察（页面权限档案 / 权限解释器）的事实源。
 *
 * <p>组织架构列表（通用列表资源 system-organizations）按登录账号所在节点及其子树收窄
 * （{@code org_path} 前缀匹配，前置校验 hook INSTITUTION_TREE_GUARD）；平台管理员全量。
 * 收窄用的是组织维度（ORG）的子树口径，不是机构单点等值。</p>
 */
@Component
public class SystemOrganizationGuardCatalogContributor implements PageGuardCatalogContributor {

    @Override
    public List<PageGuardEntry> entries() {
        return List.of(
            new PageGuardEntry("system_organization", Set.of(OrgScopeGuard.DIMENSION_KEY),
                "组织架构列表按登录账号所在节点及其子树收窄（org_path 前缀，"
                    + "通用列表前置校验 INSTITUTION_TREE_GUARD）；平台管理员全量")
        );
    }
}
