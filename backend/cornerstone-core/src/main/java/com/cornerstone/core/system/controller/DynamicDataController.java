package com.cornerstone.core.system.controller;

import com.cornerstone.core.auth.annotation.RequiresPermission;
import com.cornerstone.core.common.api.ApiResponse;
import com.cornerstone.core.common.api.PageResult;
import com.cornerstone.core.system.dto.DynamicDataBatchDeleteRequest;
import com.cornerstone.core.system.dto.DynamicDataStatusRequest;
import com.cornerstone.core.system.service.DynamicDataService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 通用单表数据接口。
 *
 * <p>所有动态表共用这一套路由，tableCode 在登记表里换成具体物理表；
 * 字段白名单来自 INFORMATION_SCHEMA，表名/列名永远不接受请求参数直传。</p>
 */
@RestController
@RequestMapping("/api/system/dynamic/{tableCode}")
@Tag(name = "通用单表数据", description = "按登记的 tableCode 对单表做分页、增删改与启停")
public class DynamicDataController {

    private final DynamicDataService dynamicDataService;

    public DynamicDataController(DynamicDataService dynamicDataService) {
        this.dynamicDataService = dynamicDataService;
    }

    @GetMapping("/page")
    @Operation(summary = "动态表分页查询",
        description = "支持 page/pageSize、keyword、字段等值、字段Gte/字段Lte、sortField/sortOrder 或 sorts、"
            + "aggregates（表尾统计，JSON 数组如 [{\"field\":\"amount\",\"op\":\"sum\"}]，"
            + "按当前筛选条件统计全部记录）")
    public ApiResponse<PageResult<Map<String, Object>>> page(@PathVariable String tableCode,
                                                             @RequestParam Map<String, String> params) {
        return ApiResponse.success("动态表数据已加载", dynamicDataService.page(tableCode, params));
    }

    @GetMapping("/{id}")
    @Operation(summary = "动态表记录详情")
    public ApiResponse<Map<String, Object>> detail(@PathVariable String tableCode,
                                                   @PathVariable Long id) {
        return ApiResponse.success("动态表记录已加载", dynamicDataService.getById(tableCode, id));
    }

    @PostMapping
    @RequiresPermission("system:dynamic-data:write")
    @Operation(summary = "新增动态表记录",
        description = "字段按表结构校验类型与必填；id、审计列、启停时间、删除列由接口维护")
    public ApiResponse<Map<String, Object>> create(@PathVariable String tableCode,
                                                   @RequestBody Map<String, Object> payload) {
        return ApiResponse.success("记录已创建", dynamicDataService.create(tableCode, payload));
    }

    @PutMapping("/{id}")
    @RequiresPermission("system:dynamic-data:write")
    @Operation(summary = "编辑动态表记录", description = "只写 payload 中出现的业务字段")
    public ApiResponse<Map<String, Object>> update(@PathVariable String tableCode,
                                                   @PathVariable Long id,
                                                   @RequestBody Map<String, Object> payload) {
        return ApiResponse.success("记录已更新", dynamicDataService.update(tableCode, id, payload));
    }

    @DeleteMapping("/{id}")
    @RequiresPermission("system:dynamic-data:write")
    @Operation(summary = "删除动态表记录", description = "逻辑删除，同时记录删除时间与删除人")
    public ApiResponse<Void> delete(@PathVariable String tableCode, @PathVariable Long id) {
        dynamicDataService.delete(tableCode, id);
        return ApiResponse.success("记录已删除", null);
    }

    @PostMapping("/batch-delete")
    @RequiresPermission("system:dynamic-data:write")
    @Operation(summary = "批量删除动态表记录", description = "单次最多 500 条，逻辑删除")
    public ApiResponse<Integer> batchDelete(@PathVariable String tableCode,
                                            @Valid @RequestBody DynamicDataBatchDeleteRequest request) {
        return ApiResponse.success("记录已删除", dynamicDataService.batchDelete(tableCode, request.ids()));
    }

    @PutMapping("/{id}/status")
    @RequiresPermission("system:dynamic-data:write")
    @Operation(summary = "启用或停用动态表记录",
        description = "同步记录启用/停用时间与人；另一对时间保留最近一次，不清空")
    public ApiResponse<Map<String, Object>> updateStatus(@PathVariable String tableCode,
                                                         @PathVariable Long id,
                                                         @Valid @RequestBody DynamicDataStatusRequest request) {
        return ApiResponse.success("记录状态已更新",
            dynamicDataService.updateStatus(tableCode, id, request.status()));
    }
}
