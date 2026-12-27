package com.cornerstone.core.system.controller;

import com.cornerstone.core.common.api.ApiResponse;
import com.cornerstone.core.common.api.PageResult;
import com.cornerstone.core.common.web.RequestParamSupport;
import com.cornerstone.core.system.dto.GenericListConditionQuery;
import com.cornerstone.core.system.dto.GenericListPageQuery;
import com.cornerstone.core.system.dto.GenericListRevealRequest;
import com.cornerstone.core.system.dto.GenericListRevealResult;
import com.cornerstone.core.common.security.SensitiveRevealSupport;
import com.cornerstone.core.system.feature.FeatureApi;
import com.cornerstone.core.system.feature.ListResourceEndpoint;
import com.cornerstone.core.system.list.GenericListService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 通用单表列表查询接口。
 *
 * <p>查询表、数据范围资源、固定过滤、默认排序与前置校验全部来自列表配置；
 * 分页与全量拆成两个端点，按 {@code page_json.paged} 匹配。访问权按
 * 「列表资源 → 页面功能」绑定判定（见 {@link ListResourceEndpoint}），
 * 未绑定任何功能的列表资源拒绝普通角色访问。</p>
 */
@RestController
@RequestMapping("/api/system/lists")
@Tag(name = "通用列表查询", description = "按列表资源配置查询单表数据，分页与全量拆成两个端点")
public class GenericListController {

    private final GenericListService genericListService;

    public GenericListController(GenericListService genericListService) {
        this.genericListService = genericListService;
    }

    @GetMapping("/{resourceCode}/page")
    @ListResourceEndpoint
    @Operation(summary = "通用列表分页查询",
        description = "按列表资源配置分页查询；支持 conditions、keyword、sortField/sortOrder 或 sorts、"
            + "aggregates；仅支持 page_json.paged=true 的资源")
    public ApiResponse<PageResult<Object>> page(@PathVariable String resourceCode,
                                                GenericListPageQuery query) {
        return ApiResponse.success("列表数据已加载",
            genericListService.page(resourceCode, query, RequestParamSupport.currentParams()));
    }

    @GetMapping("/{resourceCode}/list")
    @ListResourceEndpoint
    @Operation(summary = "通用列表全量查询",
        description = "按列表资源配置返回全量数组；支持 conditions、keyword、sortField/sortOrder 或 sorts；"
            + "仅支持 page_json.paged=false 的资源")
    public ApiResponse<List<Object>> list(@PathVariable String resourceCode,
                                          GenericListConditionQuery query) {
        return ApiResponse.success("列表数据已加载",
            genericListService.list(resourceCode, query, RequestParamSupport.currentParams()));
    }

    @PostMapping("/{resourceCode}/reveal")
    @FeatureApi(SensitiveRevealSupport.FEATURE_KEY)
    @Operation(summary = "查看敏感字段明文",
        description = "按行ID与字段名查看脱敏字段的明文；需具备 sensitive-reveal 系统能力（平台管理员直通），"
            + "并校验当前用户仍可访问该列表资源；查看范围与列表查询的固定过滤/数据范围一致")
    public ApiResponse<GenericListRevealResult> reveal(@PathVariable String resourceCode,
                                                       @RequestBody GenericListRevealRequest request) {
        return ApiResponse.success("敏感字段明文已加载",
            genericListService.reveal(resourceCode, request, RequestParamSupport.currentParams()));
    }
}
