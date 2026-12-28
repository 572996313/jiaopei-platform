package com.cornerstone.core.auth.list;

import com.cornerstone.core.system.insight.PageGuardCatalogContributor;
import com.cornerstone.core.system.insight.PageGuardEntry;
import com.cornerstone.core.tenant.service.support.DepartmentScopeGuard;
import com.cornerstone.core.tenant.service.support.OrgScopeGuard;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * 小程序账号页面的数据范围收窄登记：权限洞察（页面权限档案 / 权限解释器）的事实源。
 *
 * <p>小程序账号列表（通用列表资源 system-users-miniapp）与后台账号共用同一张
 * sys_user_account，按注册来源等值（固定 WECHAT_MINIAPP，通用列表前置校验
 * MINIAPP_USER_SCOPE_GUARD）叠加机构/部门数据范围收窄；平台管理员全量。</p>
 */
@Component
public class MiniappUserGuardCatalogContributor implements PageGuardCatalogContributor {

    @Override
    public List<PageGuardEntry> entries() {
        return List.of(
            new PageGuardEntry("system_users_miniapp",
                Set.of(OrgScopeGuard.DIMENSION_KEY, DepartmentScopeGuard.DIMENSION_KEY),
                "小程序账号列表按注册来源等值收窄（固定 WECHAT_MINIAPP，"
                    + "通用列表前置校验 MINIAPP_USER_SCOPE_GUARD），"
                    + "并叠加机构与部门数据范围（与后台账号列表同口径）；平台管理员全量")
        );
    }
}
