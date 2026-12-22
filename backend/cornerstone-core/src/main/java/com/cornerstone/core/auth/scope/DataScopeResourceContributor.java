package com.cornerstone.core.auth.scope;

import java.util.List;

/**
 * 数据范围资源声明 SPI：各业务模块声明自己表的维度归属列。
 *
 * <p>底座只认这个接口，不感知校区/班级等业务词；资源键重复或同一资源重复声明维度
 * 由 {@link DataScopeResourceRegistry} 在启动期直接失败，避免配置漂移后静默漏过滤。</p>
 */
public interface DataScopeResourceContributor {

    /** 本模块声明的全部资源。 */
    List<DataScopeResource> resources();
}
