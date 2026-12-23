package com.cornerstone.core.system.service;

import com.cornerstone.core.system.dto.DataScopeConfigSaveRequest;
import com.cornerstone.core.system.dto.DataScopeConfigView;
import com.cornerstone.core.system.dto.DataScopeResourceSummaryView;
import java.util.List;

/**
 * 数据范围资源配置：在页面上维护代码声明业务表与动态表的行级数据范围维度绑定。
 *
 * <p>页面配置按资源键整体覆盖代码声明；清除页面配置后代码声明的资源恢复默认绑定，
 * 动态表恢复不做行级过滤。</p>
 */
public interface DataScopeConfigService {

    /** 列出全部可配置资源（代码声明业务表 + 已登记动态表）及当前生效绑定。 */
    List<DataScopeResourceSummaryView> listResources();

    /** 按资源键读取配置与可选维度/列。 */
    DataScopeConfigView getByKey(String resourceKey);

    /** 按资源键整体替换维度绑定；保存后刷新注册表。 */
    DataScopeConfigView saveByKey(String resourceKey, DataScopeConfigSaveRequest request);

    /** 按资源键清除页面配置；代码资源恢复代码默认，动态表恢复不过滤。 */
    void clearByKey(String resourceKey);

    /** 读取某张动态表的数据范围配置与可选维度/列。 */
    DataScopeConfigView get(Long tableId);

    /** 整体替换某张动态表的维度绑定；保存后刷新注册表。 */
    DataScopeConfigView save(Long tableId, DataScopeConfigSaveRequest request);

    /** 清除某张动态表的数据范围配置；未配置时幂等。 */
    void clear(Long tableId);

    /** 动态表显示名称变化时同步资源展示名称；未配置时无操作。 */
    void syncLabel(Long tableId, String label);
}
