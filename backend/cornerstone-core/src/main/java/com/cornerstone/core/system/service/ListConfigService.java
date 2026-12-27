package com.cornerstone.core.system.service;

import com.cornerstone.core.common.api.PageResult;
import com.cornerstone.core.system.dto.ListConfigCreateRequest;
import com.cornerstone.core.system.dto.ListConfigMenuCountsView;
import com.cornerstone.core.system.dto.ListConfigOptionView;
import com.cornerstone.core.system.dto.ListConfigPageQuery;
import com.cornerstone.core.system.dto.ListConfigUpdateRequest;
import com.cornerstone.core.system.dto.ListConfigView;

import java.util.List;

public interface ListConfigService {

    /**
     * 管理页分页查询:支持关键字、左树菜单范围(目录含其下页面)、未挂菜单与状态筛选。
     * 配置会持续增长,管理页不再提供全量列表。
     */
    PageResult<ListConfigView> pageConfigs(ListConfigPageQuery query);

    /**
     * 左树徽标用的归类条数:一次轻量查询(只取 menu_code 列)在服务端分好类。
     */
    ListConfigMenuCountsView menuConfigCounts();

    /**
     * 菜单编辑器里的列表配置下拉：只返回下拉需要的字段，登录即可读。
     */
    List<ListConfigOptionView> listOptions();

    /**
     * 按接口路径反查启用的列表配置资源编码，供旧版列表接口复用同一套敏感展示口径。
     */
    String findResourceCodeByEndpoint(String endpoint);

    /**
     * 按资源编码取启用的列表配置,供通用列表组件消费;未配置或已停用返回 null。
     */
    ListConfigView getByResourceCode(String resourceCode);

    /**
     * 管理页按主键取完整配置:编辑与「从现有配置复制」使用,停用的配置也能读。
     */
    ListConfigView getConfig(Long id);

    ListConfigView createConfig(ListConfigCreateRequest request);

    ListConfigView updateConfig(Long id, ListConfigUpdateRequest request);

    void deleteConfig(Long id);
}
