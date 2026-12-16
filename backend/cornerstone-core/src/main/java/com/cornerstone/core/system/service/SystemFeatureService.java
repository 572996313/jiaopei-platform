package com.cornerstone.core.system.service;

import com.cornerstone.core.system.dto.FeatureEndpointCatalogView;
import com.cornerstone.core.system.dto.FeaturePageView;
import com.cornerstone.core.system.dto.FeatureSaveRequest;
import com.cornerstone.core.system.dto.FeatureView;
import java.util.List;

/** 页面功能维护：业务人员在这里维护「页面有哪些功能、功能能访问哪些接口」。 */
public interface SystemFeatureService {

    /** 按页面返回功能清单；角色授权弹窗与维护页共用。 */
    List<FeaturePageView> pages();

    FeatureView detail(Long featureId);

    FeatureEndpointCatalogView endpointCatalog();

    FeatureView create(FeatureSaveRequest request);

    FeatureView update(Long featureId, FeatureSaveRequest request);

    void delete(Long featureId);
}