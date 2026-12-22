package com.cornerstone.support;

import com.cornerstone.core.auth.scope.DataScopeApplier;
import com.cornerstone.core.auth.scope.DataScopeResourceRegistry;
import com.cornerstone.core.tenant.service.support.OrgDataScopeDimensionApplier;
import com.cornerstone.module.education.support.ClassDataScopeDimensionApplier;
import com.cornerstone.module.education.support.EducationDataScopeResourceContributor;
import com.cornerstone.module.organization.service.support.CampusDataScopeDimensionApplier;
import com.cornerstone.module.organization.service.support.OrganizationDataScopeResourceContributor;
import java.util.List;

/**
 * 单测用的真实数据范围执行器：登记组织/教务资源与维度执行器，行为与线上一致。
 *
 * <p>纯单测没有登录态时各守卫一律不追加条件；需要验证范围的用例自行设置
 * {@code SecurityContextHolder}。不用 mock 是因为 mock 的 {@code apply} 什么都不做，
 * 会把列表范围断言变成假阳性。</p>
 */
public final class DataScopeTestSupport {

    private DataScopeTestSupport() {
    }

    public static DataScopeApplier applier() {
        DataScopeResourceRegistry registry = new DataScopeResourceRegistry(List.of(
            new OrganizationDataScopeResourceContributor(),
            new EducationDataScopeResourceContributor()));
        return new DataScopeApplier(registry, List.of(
            new OrgDataScopeDimensionApplier(),
            new CampusDataScopeDimensionApplier(),
            new ClassDataScopeDimensionApplier()));
    }
}
