package com.cornerstone.core.audit.controller;

import com.cornerstone.core.audit.dto.OperLogPageQuery;
import com.cornerstone.core.audit.dto.OperLogView;
import com.cornerstone.core.audit.service.OperLogQueryService;
import com.cornerstone.core.system.feature.FeatureApi;
import com.cornerstone.core.common.api.ApiResponse;
import com.cornerstone.core.common.api.PageResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 操作留痕日志查询接口。查询本身不记录操作日志(读操作不入库,
 * 避免日志查询造成日志刷屏)。
 */
@RestController
@RequestMapping("/api/system/operlogs")
@Tag(name = "操作日志", description = "操作留痕日志查询")
@FeatureApi("system_oper_log")
public class OperLogController {

    private final OperLogQueryService operLogQueryService;

    public OperLogController(OperLogQueryService operLogQueryService) {
        this.operLogQueryService = operLogQueryService;
    }

    @Operation(summary = "操作日志分页查询",
        description = "筛选走 conditions(JSON 数组字符串)，可查字段与操作符："
            + "username/operation/path/clientIp(eq、contains)、actionType/portal(eq、in)、"
            + "loginProvider/method/success(eq)、durationMs(gte、lte)、createdAt(gte、lte，格式 yyyy-MM-dd HH:mm:ss)；"
            + "排序走 sortField/sortOrder，默认按 createdAt 倒序；"
            + "聚合走 aggregates(JSON 数组字符串，如 [{\"field\":\"durationMs\",\"op\":\"avg\"}]，"
            + "op 支持 sum/avg，按当前筛选条件统计全部记录、与页码无关)。"
            + "未指定时间范围时默认只查最近 N 个月(系统参数 audit.partition.query_window_months，默认 6，"
            + "0=查全史)，显式给出 createdAt 条件则以所选为准")
    @GetMapping
    public ApiResponse<PageResult<OperLogView>> page(@Validated @ParameterObject OperLogPageQuery query) {
        return ApiResponse.success("操作日志已加载", operLogQueryService.page(query));
    }
}