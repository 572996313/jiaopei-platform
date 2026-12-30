package com.cornerstone.core.system.controller;

import com.cornerstone.core.common.api.ApiResponse;
import com.cornerstone.core.system.dto.UpgradeOrderCreateRequest;
import com.cornerstone.core.system.dto.UpgradeOrderDetailView;
import com.cornerstone.core.system.dto.UpgradeOrderItemCheckRequest;
import com.cornerstone.core.system.dto.UpgradeOrderView;
import com.cornerstone.core.system.feature.FeatureManaged;
import com.cornerstone.core.system.service.UpgradeGovernanceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 升级治理二期：升级工单（状态机 + 核对清单签核）。
 *
 * <p>本控制器的接口访问由功能权限链路判定（{@link FeatureManaged}）：平台管理员直通，
 * 其他角色需要在角色授权里获得「升级工单」页；接口绑定由
 * {@code UpgradeGovernanceFeatureRegistrar} 启动时幂等补齐。</p>
 */
@RestController
@RequestMapping("/api/system/upgrade-orders")
@Tag(name = "升级治理-升级工单", description = "按版本区间生成核对清单、逐条签核并顺位推进升级状态机")
@FeatureManaged
public class UpgradeOrderController {

    private final UpgradeGovernanceService governanceService;

    public UpgradeOrderController(UpgradeGovernanceService governanceService) {
        this.governanceService = governanceService;
    }

    @GetMapping
    @Operation(summary = "升级工单列表", description = "按项目与状态查询升级工单，带核对清单条数统计")
    public ApiResponse<List<UpgradeOrderView>> list(
        @RequestParam(required = false) Long projectId,
        @RequestParam(required = false) String status) {
        return ApiResponse.success("升级工单已加载", governanceService.listOrders(projectId, status));
    }

    @GetMapping("/{id}")
    @Operation(summary = "升级工单详情", description = "返回工单、核对清单明细与项目当前偏差登记")
    public ApiResponse<UpgradeOrderDetailView> detail(@PathVariable Long id) {
        return ApiResponse.success("升级工单已加载", governanceService.detailOrder(id));
    }

    @PostMapping
    @Operation(summary = "新建升级工单", description = "选项目与目标版本，按版本区间从迁移档案生成核对清单")
    public ApiResponse<UpgradeOrderDetailView> create(@Valid @RequestBody UpgradeOrderCreateRequest request) {
        return ApiResponse.success("升级工单已创建", governanceService.createOrder(request));
    }

    @PostMapping("/{id}/items/{itemId}/check")
    @Operation(summary = "签核核对清单单条", description = "对待核对工单的一条清单给出已确认/有风险/摘出结论")
    public ApiResponse<UpgradeOrderDetailView> checkItem(@PathVariable Long id,
                                                         @PathVariable Long itemId,
                                                         @Valid @RequestBody UpgradeOrderItemCheckRequest request) {
        return ApiResponse.success("清单已签核", governanceService.checkItem(id, itemId, request));
    }

    @PostMapping("/{id}/advance")
    @Operation(summary = "推进工单状态", description = "顺位推进：核对完成 → 回放已验证 → 已执行 → 已验收（验收通过回写项目版本）")
    public ApiResponse<UpgradeOrderDetailView> advance(@PathVariable Long id) {
        return ApiResponse.success("工单已推进", governanceService.advanceOrder(id));
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "取消升级工单", description = "取消进行中的工单；已验收或已取消的工单不能取消")
    public ApiResponse<UpgradeOrderDetailView> cancel(@PathVariable Long id) {
        return ApiResponse.success("工单已取消", governanceService.cancelOrder(id));
    }
}
