package com.cornerstone.core.system.service;

import com.cornerstone.core.system.dto.PermissionInsightViews.PermissionExplainView;
import com.cornerstone.core.system.dto.PermissionInsightViews.PermissionProfileView;

/**
 * 权限洞察：页面权限档案 + 权限解释器。
 *
 * <p>只读聚合，回答两个问题：「每个页面被哪些权限层管着」（档案）与
 * 「某个账号在某个页面实际能看到什么」（解释器）。解释口径与登录快照完全同源
 * （{@code DataScopeSnapshotResolver}），不是另算一份。</p>
 */
public interface PermissionInsightService {

    /** 整站页面权限档案：页面入口、页面功能、数据范围守卫登记、未绑定读接口。 */
    PermissionProfileView profile();

    /** 解释某个账号在某个页面的完整决策链：入口、功能、各维度生效范围与预计可见行数。 */
    PermissionExplainView explain(Long userId, String menuCode);
}
