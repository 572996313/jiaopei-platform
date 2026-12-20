package com.cornerstone.core.system.insight;

import java.util.List;

/**
 * 页面守卫登记 SPI：各业务模块声明自己页面的数据范围收窄情况，
 * 权限洞察（页面权限档案 / 权限解释器）聚合后展示给管理员。
 */
public interface PageGuardCatalogContributor {

    List<PageGuardEntry> entries();
}
