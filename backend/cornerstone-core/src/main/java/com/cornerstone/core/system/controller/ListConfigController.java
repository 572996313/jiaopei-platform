package com.cornerstone.core.system.controller;

import com.cornerstone.core.auth.annotation.RequiresPermission;
import com.cornerstone.core.common.api.ApiResponse;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.system.dto.ListConfigCreateRequest;
import com.cornerstone.core.system.dto.ListConfigOptionView;
import com.cornerstone.core.system.dto.ListConfigUpdateRequest;
import com.cornerstone.core.system.dto.ListConfigView;
import com.cornerstone.core.system.dto.MenuView;
import com.cornerstone.core.system.service.ListConfigService;
import com.cornerstone.core.system.service.SystemMenuService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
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
public class ListConfigController {

    private final ListConfigService listConfigService;
    private final SystemMenuService systemMenuService;

    public ListConfigController(ListConfigService listConfigService, SystemMenuService systemMenuService) {
        this.listConfigService = listConfigService;
        this.systemMenuService = systemMenuService;
    }

    @GetMapping("/menu-options")
    @RequiresPermission("system:list-config:manage")
    @Operation(summary = "获取列表配置可归类的菜单结构",
        description = "仅后台端(portal=admin)的目录与页面节点,不含按钮;供列表配置页按菜单归类使用")
    public ApiResponse<List<MenuView>> menuOptions() {
        return ApiResponse.success("菜单结构已加载", systemMenuService.listConfigMenuOptions());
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

    @GetMapping
    @RequiresPermission("system:list-config:manage")
    @Operation(summary = "获取全部列表配置")
    public ApiResponse<List<ListConfigView>> list() {
        return ApiResponse.success("列表配置已加载", listConfigService.listConfigs());
    }

    @PostMapping
    @RequiresPermission("system:list-config:manage")
    @Operation(summary = "创建列表配置")
    public ApiResponse<ListConfigView> create(@Valid @RequestBody ListConfigCreateRequest request) {
        return ApiResponse.success("列表配置已创建", listConfigService.createConfig(request));
    }

    @PutMapping("/{id}")
    @RequiresPermission("system:list-config:manage")
    @Operation(summary = "更新列表配置")
    public ApiResponse<ListConfigView> update(@PathVariable Long id, @Valid @RequestBody ListConfigUpdateRequest request) {
        return ApiResponse.success("列表配置已更新", listConfigService.updateConfig(id, request));
    }

    @DeleteMapping("/{id}")
    @RequiresPermission("system:list-config:manage")
    @Operation(summary = "删除列表配置")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        listConfigService.deleteConfig(id);
        return ApiResponse.success("列表配置已删除", null);
    }
}
