package com.cornerstone.core.system.controller;

import com.cornerstone.core.common.api.ApiResponse;
import com.cornerstone.core.common.api.PageResult;
import com.cornerstone.core.system.dto.GenericListConditionQuery;
import com.cornerstone.core.system.dto.GenericListPageQuery;
import com.cornerstone.core.system.feature.ListResourceEndpoint;
import com.cornerstone.core.system.list.GenericListService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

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
            genericListService.page(resourceCode, query, currentQueryParams()));
    }

    @GetMapping("/{resourceCode}/list")
    @ListResourceEndpoint
    @Operation(summary = "通用列表全量查询",
        description = "按列表资源配置返回全量数组；支持 conditions、keyword、sortField/sortOrder 或 sorts；"
            + "仅支持 page_json.paged=false 的资源")
    public ApiResponse<List<Object>> list(@PathVariable String resourceCode,
                                          GenericListConditionQuery query) {
        return ApiResponse.success("列表数据已加载",
            genericListService.list(resourceCode, query, currentQueryParams()));
    }

    /**
     * 收全量查询参数原样透传给服务层：底座 DTO 只声明核心参数（institutionId/status 等），
     * 业务模块的 hook 需要的参数（如各模块自己的范围参数）由 hook 按名字自行读取，
     * 底座不再认识业务参数名。控制器方法签名保持不变，避免 handlerKey 变化影响已有授权绑定。
     */
    private Map<String, String> currentQueryParams() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (!(attributes instanceof ServletRequestAttributes servlet) || servlet.getRequest() == null) {
            return Map.of();
        }
        Map<String, String> params = new LinkedHashMap<>();
        servlet.getRequest().getParameterMap().forEach((name, values) -> {
            if (name != null && values != null && values.length > 0 && values[0] != null) {
                params.put(name, values[0]);
            }
        });
        return params;
    }
}
