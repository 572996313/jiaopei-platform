package com.cornerstone.core.system.controller;

import com.cornerstone.core.auth.annotation.RequiresPermission;
import com.cornerstone.core.common.api.ApiResponse;
import com.cornerstone.core.system.dto.DataScopeConfigSaveRequest;
import com.cornerstone.core.system.dto.DataScopeConfigView;
import com.cornerstone.core.system.dto.DynamicColumnView;
import com.cornerstone.core.system.dto.DynamicTableAvailableView;
import com.cornerstone.core.system.dto.DynamicTableCreateRequest;
import com.cornerstone.core.system.dto.DynamicTableStatusRequest;
import com.cornerstone.core.system.dto.DynamicTableUpdateRequest;
import com.cornerstone.core.system.dto.DynamicTableView;
import com.cornerstone.core.system.service.DataScopeConfigService;
import com.cornerstone.core.system.service.DynamicTableService;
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
@RequestMapping("/api/system/dynamic-tables")
@Tag(name = "动态表登记", description = "把管理员先建好的物理表登记为通用单表接口可访问的资源")
public class DynamicTableController {

    private final DynamicTableService dynamicTableService;
    private final DataScopeConfigService dataScopeConfigService;

    public DynamicTableController(DynamicTableService dynamicTableService,
                                  DataScopeConfigService dataScopeConfigService) {
        this.dynamicTableService = dynamicTableService;
        this.dataScopeConfigService = dataScopeConfigService;
    }

    @GetMapping
    @RequiresPermission("system:dynamic-table:manage")
    @Operation(summary = "获取动态表登记列表", description = "附带字段数量；物理表结构异常时返回 schemaError")
    public ApiResponse<List<DynamicTableView>> list() {
        return ApiResponse.success("动态表登记已加载", dynamicTableService.list());
    }

    @GetMapping("/available")
    @RequiresPermission("system:dynamic-table:manage")
    @Operation(summary = "获取可登记的物理表", description = "列出当前库的基础表，并标记是否已登记")
    public ApiResponse<List<DynamicTableAvailableView>> available() {
        return ApiResponse.success("可登记物理表已加载", dynamicTableService.availableTables());
    }

    @GetMapping("/{id}/columns")
    @RequiresPermission("system:dynamic-table:manage")
    @Operation(summary = "获取登记的字段结构", description = "按 INFORMATION_SCHEMA 实时读取，不落库")
    public ApiResponse<List<DynamicColumnView>> columns(@PathVariable Long id) {
        return ApiResponse.success("字段结构已加载", dynamicTableService.columns(id));
    }

    @PostMapping
    @RequiresPermission("system:dynamic-table:manage")
    @Operation(summary = "登记动态表", description = "校验物理表存在、必备列齐全后登记")
    public ApiResponse<DynamicTableView> create(@Valid @RequestBody DynamicTableCreateRequest request) {
        return ApiResponse.success("动态表已登记", dynamicTableService.create(request));
    }

    @PutMapping("/{id}")
    @RequiresPermission("system:dynamic-table:manage")
    @Operation(summary = "更新动态表登记", description = "只允许改显示名称与备注；表编码和物理表名创建后不可修改")
    public ApiResponse<DynamicTableView> update(@PathVariable Long id,
                                                @Valid @RequestBody DynamicTableUpdateRequest request) {
        return ApiResponse.success("动态表登记已更新", dynamicTableService.update(id, request));
    }

    @PutMapping("/{id}/status")
    @RequiresPermission("system:dynamic-table:manage")
    @Operation(summary = "启用或停用动态表", description = "停用后通用数据接口不再接受该 tableCode")
    public ApiResponse<DynamicTableView> updateStatus(@PathVariable Long id,
                                                      @Valid @RequestBody DynamicTableStatusRequest request) {
        return ApiResponse.success("动态表状态已更新", dynamicTableService.updateStatus(id, request));
    }

    @DeleteMapping("/{id}")
    @RequiresPermission("system:dynamic-table:manage")
    @Operation(summary = "删除动态表登记", description = "只删登记，不删除物理表和数据")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        dynamicTableService.delete(id);
        return ApiResponse.success("动态表登记已删除", null);
    }

    @GetMapping("/{id}/data-scope")
    @RequiresPermission("system:dynamic-table:manage")
    @Operation(summary = "获取动态表数据范围配置", description = "返回可配置维度、数字列与当前维度绑定")
    public ApiResponse<DataScopeConfigView> dataScope(@PathVariable Long id) {
        return ApiResponse.success("数据范围配置已加载", dataScopeConfigService.get(id));
    }

    @PutMapping("/{id}/data-scope")
    @RequiresPermission("system:dynamic-table:manage")
    @Operation(summary = "保存动态表数据范围配置", description = "整体替换维度绑定，保存后通用单表接口立即按新配置过滤")
    public ApiResponse<DataScopeConfigView> saveDataScope(@PathVariable Long id,
                                                          @RequestBody DataScopeConfigSaveRequest request) {
        return ApiResponse.success("数据范围配置已保存",
            dataScopeConfigService.save(id, request));
    }

    @DeleteMapping("/{id}/data-scope")
    @RequiresPermission("system:dynamic-table:manage")
    @Operation(summary = "清除动态表数据范围配置", description = "清除后该动态表恢复不做行级数据范围过滤")
    public ApiResponse<Void> clearDataScope(@PathVariable Long id) {
        dataScopeConfigService.clear(id);
        return ApiResponse.success("数据范围配置已清除", null);
    }
}
