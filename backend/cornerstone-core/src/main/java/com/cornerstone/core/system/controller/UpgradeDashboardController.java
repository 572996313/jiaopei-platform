package com.cornerstone.core.system.controller;

import com.cornerstone.core.common.api.ApiResponse;
import com.cornerstone.core.system.domain.entity.UpgradeInspectionEntity;
import com.cornerstone.core.system.dto.UpgradeDashboardView;
import com.cornerstone.core.system.dto.UpgradeInspectionView;
import com.cornerstone.core.system.feature.FeatureManaged;
import com.cornerstone.core.system.service.UpgradeSupervisionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 升级治理三期：监督看板与巡检。
 *
 * <p>本控制器的接口访问由功能权限链路判定（{@link FeatureManaged}）：平台管理员直通，
 * 其他角色需要在角色授权里获得「监督看板」页。接口绑定由
 * {@code UpgradeSupervisionFeatureRegistrar} 启动时幂等补齐：读接口绑「查看监督看板」，
 * 写接口（发起巡检）绑「发起升级巡检」。</p>
 */
@RestController
@RequestMapping("/api/system/upgrade-dashboard")
@Tag(name = "升级治理-监督看板", description = "迁移合规、项目滞后、未闭环工单实时对账与巡检记录")
@FeatureManaged
public class UpgradeDashboardController {

    private final UpgradeSupervisionService supervisionService;

    public UpgradeDashboardController(UpgradeSupervisionService supervisionService) {
        this.supervisionService = supervisionService;
    }

    @GetMapping
    @Operation(summary = "监督看板", description = "实时对账迁移合规、项目滞后、未闭环工单、规则停用与最近一次巡检快照")
    public ApiResponse<UpgradeDashboardView> dashboard() {
        return ApiResponse.success("监督看板已加载", supervisionService.dashboard());
    }

    @PostMapping("/inspections")
    @Operation(summary = "立即巡检", description = "实时对账并落一条巡检记录快照（只读对账，不改业务数据）")
    public ApiResponse<UpgradeInspectionView> runInspection() {
        return ApiResponse.success("巡检已完成",
            supervisionService.runInspection(UpgradeInspectionEntity.TRIGGER_MANUAL));
    }

    @GetMapping("/inspections")
    @Operation(summary = "巡检历史", description = "按巡检时间倒序返回巡检记录快照，limit 夹在 1~100")
    public ApiResponse<List<UpgradeInspectionView>> inspections(
        @RequestParam(defaultValue = "20") int limit) {
        return ApiResponse.success("巡检历史已加载", supervisionService.listInspections(limit));
    }
}
