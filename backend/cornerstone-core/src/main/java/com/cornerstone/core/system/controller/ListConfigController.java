package com.cornerstone.core.system.controller;

import com.cornerstone.core.system.feature.FeatureApi;
import com.cornerstone.core.common.api.ApiResponse;
import com.cornerstone.core.common.api.PageResult;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.system.dto.ListConfigCreateRequest;
import com.cornerstone.core.system.dto.ListConfigMenuCatalogView;
import com.cornerstone.core.system.dto.ListConfigMenuCountsView;
import com.cornerstone.core.system.dto.ListConfigOptionView;
import com.cornerstone.core.system.dto.ListConfigPageQuery;
import com.cornerstone.core.system.dto.ListConfigReferenceView;
import com.cornerstone.core.system.dto.ListConfigUpdateRequest;
import com.cornerstone.core.system.dto.ListConfigView;
import com.cornerstone.core.system.service.ListConfigService;
import com.cornerstone.core.system.service.SystemMenuService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/system/list-configs")
@Tag(name = "列表页配置", description = "可配置列表页的展示列与查询条件配置")
@FeatureApi({"list-config-copy", "list-config-create", "list-config-delete", "list-config-edit"})
public class ListConfigController {

    private final ListConfigService listConfigService;
    private final SystemMenuService systemMenuService;

    public ListConfigController(ListConfigService listConfigService, SystemMenuService systemMenuService) {
        this.listConfigService = listConfigService;
        this.systemMenuService = systemMenuService;
    }

    @GetMapping("/menu-options")
    @Operation(summary = "获取列表配置可归类的菜单结构",
        description = "仅后台端(portal=admin)的目录与页面节点,不含按钮;同时返回各菜单已配置条数,"
            + "供左树徽标使用——不再要求客户端拉全量配置自行统计")
    public ApiResponse<ListConfigMenuCatalogView> menuOptions() {
        ListConfigMenuCountsView counts = listConfigService.menuConfigCounts();
        ListConfigMenuCatalogView catalog = new ListConfigMenuCatalogView(
            systemMenuService.listConfigMenuOptions(), counts.configCounts(),
            counts.total(), counts.unlinkedTotal());
        return ApiResponse.success("菜单结构已加载", catalog);
    }

    @Operation(summary = "按资源编码取启用的列表配置", description = "供通用列表组件消费,仅需登录,不要求配置管理权限")
    @GetMapping("/code/{resourceCode}")
    public ApiResponse<ListConfigView> getByResourceCode(@PathVariable String resourceCode) {
        ListConfigView view = listConfigService.getByResourceCode(resourceCode);
        if (view == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "列表配置不存在或未启用：" + resourceCode);
        }
        return ApiResponse.success("列表配置已加载", view);
    }

    @Operation(summary = "获取列表配置下拉选项",
        description = "供「菜单管理」选择通用列表页绑定的资源编码;仅需登录,不返回 JSON 配置")
    @GetMapping("/options")
    public ApiResponse<List<ListConfigOptionView>> options() {
        return ApiResponse.success("列表配置选项已加载", listConfigService.listOptions());
    }

    @GetMapping("/page")
    @Operation(summary = "列表配置分页列表",
        description = "支持关键字(资源编码/名称/备注)、左树菜单范围(目录节点含其下所有页面)、"
            + "未挂菜单与状态筛选;表头排序字段见各列说明")
    public ApiResponse<PageResult<ListConfigView>> page(@Valid @ParameterObject ListConfigPageQuery query) {
        return ApiResponse.success("列表配置已加载", listConfigService.pageConfigs(query));
    }

    @GetMapping("/{resourceCode}/references")
    @Operation(summary = "查询列表配置被哪些菜单引用",
        description = "现场扫描菜单 props_json 派生引用关系(不维护登记表),"
            + "供配置维护页展示影响面与保存前确认;仅需登录,不要求配置管理权限")
    public ApiResponse<List<ListConfigReferenceView>> references(@PathVariable String resourceCode) {
        return ApiResponse.success("引用方已加载", listConfigService.findReferences(resourceCode));
    }

    @GetMapping("/{id}")
    @Operation(summary = "获取列表配置详情", description = "含 JSON 配置;供管理页编辑与复制使用,停用的配置也可读")
    public ApiResponse<ListConfigView> detail(@PathVariable Long id) {
        return ApiResponse.success("列表配置已加载", listConfigService.getConfig(id));
    }

    @PostMapping
    @Operation(summary = "创建列表配置")
    public ApiResponse<ListConfigView> create(@Valid @RequestBody ListConfigCreateRequest request) {
        return ApiResponse.success("列表配置已创建", listConfigService.createConfig(request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "更新列表配置")
    public ApiResponse<ListConfigView> update(@PathVariable Long id, @Valid @RequestBody ListConfigUpdateRequest request) {
        return ApiResponse.success("列表配置已更新", listConfigService.updateConfig(id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除列表配置")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        listConfigService.deleteConfig(id);
        return ApiResponse.success("列表配置已删除", null);
    }
}
