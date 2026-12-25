package com.cornerstone.core.system.service;

import com.cornerstone.core.system.dto.FeatureOverviewViews.FeatureOverviewView;

public interface PermissionOverviewService {

    /**
     * 功能视角总览：页面 → 功能 → 绑定接口/持有角色，并列出未纳管写接口。
     */
    FeatureOverviewView featureOverview();
}
