package com.cornerstone.core.system.service;

import com.cornerstone.core.common.api.PageResult;
import com.cornerstone.core.system.dto.ListConfigCreateRequest;
import com.cornerstone.core.system.dto.ListConfigMenuCountsView;
import com.cornerstone.core.system.dto.ListConfigOptionView;
import com.cornerstone.core.system.dto.ListConfigPageQuery;
import com.cornerstone.core.system.dto.ListConfigReferenceView;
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
     * 附带 page_json 的 paged 标记，供「左树列表配置」这类必须全量取数的参数只列全量配置。
     */
    List<ListConfigOptionView> listOptions();

    /**
     * 查询一份列表配置被哪些菜单引用(主列表/左树等)。
     * 引用关系不维护登记表,现场扫描菜单 props_json 派生——登记表本身要人维护,
     * 会变成新的漂移源;菜单表只有几百行,扫描开销可忽略。
     * 供配置维护页展示影响面,以及保存/删除时的引用方护栏。
     */
    List<ListConfigReferenceView> findReferences(String resourceCode);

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
