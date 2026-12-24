package com.cornerstone.core.system.controller;

import com.cornerstone.core.auth.annotation.RequiresPermission;
import com.cornerstone.core.common.api.ApiResponse;
import com.cornerstone.core.common.model.ConditionQuery;
import com.cornerstone.core.system.dto.DictCategoryView;
import com.cornerstone.core.system.dto.DictItemCreateRequest;
import com.cornerstone.core.system.dto.DictItemUpdateRequest;
import com.cornerstone.core.system.dto.DictItemView;
import com.cornerstone.core.system.dto.DictOptionGroupView;
import com.cornerstone.core.system.dto.DictTypeCreateRequest;
import com.cornerstone.core.system.dto.DictTypeUpdateRequest;
import com.cornerstone.core.system.dto.DictTypeView;
import com.cornerstone.core.system.dto.DictUsageView;
import com.cornerstone.core.system.service.DictUsageService;
import com.cornerstone.core.system.service.SystemDictService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/system/dicts")
@Tag(name = "系统管理")
public class SystemDictController {

    private final SystemDictService systemDictService;
    private final DictUsageService dictUsageService;

    public SystemDictController(SystemDictService systemDictService, DictUsageService dictUsageService) {
        this.systemDictService = systemDictService;
        this.dictUsageService = dictUsageService;
    }

    @Operation(summary = "获取字典类型列表")
    @GetMapping("/types")
    @RequiresPermission("system:dict:manage")
    public ApiResponse<List<DictTypeView>> types() {
        return ApiResponse.success("字典类型列表已加载", systemDictService.listTypes());
    }

    @Operation(summary = "搜索字典类型", description = "同时匹配类型编码/名称/备注与条目编码/名称/值,用于管理页跨类型定位;可按分类/状态过滤,category=__uncategorized__ 表示未分类;支持服务端排序(sortField/sortOrder 或 sorts)")
    @GetMapping("/types/search")
    @RequiresPermission("system:dict:manage")
    public ApiResponse<List<DictTypeView>> searchTypes(
        @RequestParam(required = false) String keyword,
        @RequestParam(required = false) String category,
        @RequestParam(required = false) String status,
        ConditionQuery query) {
        return ApiResponse.success("字典类型搜索完成",
            systemDictService.searchTypes(keyword, category, status, query));
    }

    @Operation(summary = "获取字典分类选项", description = "返回已使用的分类,includeUncategorized=true 时追加「未分类」筛选项(值 __uncategorized__)")
    @GetMapping("/types/categories")
    @RequiresPermission("system:dict:manage")
    public ApiResponse<List<DictCategoryView>> categories(
        @RequestParam(defaultValue = "false") boolean includeUncategorized) {
        List<DictCategoryView> views = new ArrayList<>();
        for (String category : systemDictService.listCategories()) {
            views.add(new DictCategoryView(category, category));
        }
        if (includeUncategorized) {
            views.add(new DictCategoryView("__uncategorized__", "未分类"));
        }
        return ApiResponse.success("字典分类选项已加载", views);
    }

    @Operation(summary = "按类型ID获取字典条目", description = "供配置化字典页面使用;typeId 为空时返回空数组,keyword 匹配条目编码/名称/值;支持服务端排序(sortField/sortOrder 或 sorts)")
    @GetMapping("/items")
    @RequiresPermission("system:dict:manage")
    public ApiResponse<List<DictItemView>> itemsByType(
        @RequestParam(required = false) Long typeId,
        @RequestParam(required = false) String keyword,
        @RequestParam(required = false) String status,
        ConditionQuery query) {
        return ApiResponse.success("字典条目列表已加载",
            systemDictService.listItemsByTypeId(typeId, keyword, status, query));
    }

    @Operation(summary = "获取字典类型下的条目")
    @GetMapping("/types/{typeCode}/items")
    @RequiresPermission("system:dict:manage")
    public ApiResponse<List<DictItemView>> items(@PathVariable String typeCode) {
        return ApiResponse.success("字典条目列表已加载", systemDictService.listItems(typeCode));
    }

    @Operation(summary = "字典引用位置", description = "扫描列表配置的列/筛选/旧表单、通用表单字段与选项数据源，"
        + "回答该字典类型被哪些页面配置引用；用于字典管理页的「查看引用」与删除守卫")
    @GetMapping("/types/{typeCode}/usages")
    @RequiresPermission("system:dict:manage")
    public ApiResponse<List<DictUsageView>> usages(@PathVariable String typeCode) {
        return ApiResponse.success("字典引用位置已加载", dictUsageService.listUsages(typeCode));
    }

    @Operation(summary = "字典选项", description = "供业务表单下拉使用,仅需登录,不要求字典管理权限;只返回启用类型的启用条目,typeCodes 为空时返回全部启用类型")
    @GetMapping("/options")
    public ApiResponse<List<DictOptionGroupView>> options(@RequestParam(required = false) String typeCodes) {
        List<String> codes = typeCodes == null || typeCodes.isBlank()
            ? List.of()
            : Arrays.stream(typeCodes.split(","))
                .map(String::trim)
                .filter(code -> !code.isEmpty())
                .toList();
        return ApiResponse.success("字典选项已加载", systemDictService.listOptions(codes));
    }

    @Operation(summary = "创建字典类型")
    @PostMapping("/types")
    @RequiresPermission("system:dict:manage")
    public ApiResponse<DictTypeView> createType(@Valid @RequestBody DictTypeCreateRequest request) {
        return ApiResponse.success("字典类型已创建", systemDictService.createType(request));
    }

    @Operation(summary = "更新字典类型")
    @PutMapping("/types/{id}")
    @RequiresPermission("system:dict:manage")
    public ApiResponse<DictTypeView> updateType(@PathVariable Long id, @Valid @RequestBody DictTypeUpdateRequest request) {
        return ApiResponse.success("字典类型已更新", systemDictService.updateType(id, request));
    }

    @Operation(summary = "删除字典类型")
    @DeleteMapping("/types/{id}")
    @RequiresPermission("system:dict:manage")
    public ApiResponse<Void> deleteType(@PathVariable Long id) {
        systemDictService.deleteType(id);
        return ApiResponse.success("字典类型已删除", null);
    }

    @Operation(summary = "创建字典条目")
    @PostMapping("/items")
    @RequiresPermission("system:dict:manage")
    public ApiResponse<DictItemView> createItem(@Valid @RequestBody DictItemCreateRequest request) {
        return ApiResponse.success("字典条目已创建", systemDictService.createItem(request));
    }

    @Operation(summary = "更新字典条目")
    @PutMapping("/items/{id}")
    @RequiresPermission("system:dict:manage")
    public ApiResponse<DictItemView> updateItem(@PathVariable Long id, @Valid @RequestBody DictItemUpdateRequest request) {
        return ApiResponse.success("字典条目已更新", systemDictService.updateItem(id, request));
    }

    @Operation(summary = "删除字典条目")
    @DeleteMapping("/items/{id}")
    @RequiresPermission("system:dict:manage")
    public ApiResponse<Void> deleteItem(@PathVariable Long id) {
        systemDictService.deleteItem(id);
        return ApiResponse.success("字典条目已删除", null);
    }
}
