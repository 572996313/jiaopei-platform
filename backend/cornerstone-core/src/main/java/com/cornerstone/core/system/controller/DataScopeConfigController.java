package com.cornerstone.core.system.controller;

import com.cornerstone.core.auth.annotation.RequiresPermission;
import com.cornerstone.core.common.api.ApiResponse;
import com.cornerstone.core.system.dto.DataScopeConfigSaveRequest;
import com.cornerstone.core.system.dto.DataScopeConfigView;
import com.cornerstone.core.system.dto.DataScopeResourceSummaryView;
import com.cornerstone.core.system.service.DataScopeConfigService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/system/data-scope-resources")
@Tag(name = "数据范围配置", description = "页面维护代码声明业务表与动态表的行级数据范围维度绑定")
public class DataScopeConfigController {

    private final DataScopeConfigService dataScopeConfigService;

    public DataScopeConfigController(DataScopeConfigService dataScopeConfigService) {
        this.dataScopeConfigService = dataScopeConfigService;
    }

    @GetMapping
    @RequiresPermission("system:dynamic-table:manage")
    @Operation(summary = "获取数据范围资源列表", description = "汇总代码声明业务表与已登记动态表，并给出当前生效绑定")
    public ApiResponse<List<DataScopeResourceSummaryView>> list() {
        return ApiResponse.success("数据范围资源已加载", dataScopeConfigService.listResources());
    }

    @GetMapping("/{resourceKey}")
    @RequiresPermission("system:dynamic-table:manage")
    @Operation(summary = "获取数据范围资源配置", description = "返回可选维度、数字列、代码默认绑定与当前页面绑定")
    public ApiResponse<DataScopeConfigView> get(@PathVariable String resourceKey) {
        return ApiResponse.success("数据范围配置已加载",
            dataScopeConfigService.getByKey(resourceKey));
    }

    @PutMapping("/{resourceKey}")
    @RequiresPermission("system:dynamic-table:manage")
    @Operation(summary = "保存数据范围资源配置", description = "整体替换维度绑定，保存后立即生效并覆盖代码默认绑定")
    public ApiResponse<DataScopeConfigView> save(@PathVariable String resourceKey,
                                                 @RequestBody DataScopeConfigSaveRequest request) {
        return ApiResponse.success("数据范围配置已保存",
            dataScopeConfigService.saveByKey(resourceKey, request));
    }

    @DeleteMapping("/{resourceKey}")
    @RequiresPermission("system:dynamic-table:manage")
    @Operation(summary = "清除数据范围资源配置", description = "代码资源恢复代码默认绑定；动态表恢复不做行级过滤")
    public ApiResponse<Void> clear(@PathVariable String resourceKey) {
        dataScopeConfigService.clearByKey(resourceKey);
        return ApiResponse.success("数据范围配置已清除", null);
    }
}
