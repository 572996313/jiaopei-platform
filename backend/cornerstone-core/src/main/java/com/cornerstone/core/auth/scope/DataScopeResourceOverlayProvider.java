package com.cornerstone.core.auth.scope;

import java.util.List;

/**
 * 页面配置数据范围资源的加载入口（底座 SPI）。
 *
 * <p>由系统配置侧从数据库读取「动态表 → 维度绑定」并组装成 {@link DataScopeResource}；
 * 注册表在首次使用与配置保存后调用，不直接依赖具体存储实现。</p>
 */
public interface DataScopeResourceOverlayProvider {

    /** 读取全部页面配置的数据范围资源；读取或组装失败直接抛出，不允许静默跳过。 */
    List<DataScopeResource> loadConfigured();
}
