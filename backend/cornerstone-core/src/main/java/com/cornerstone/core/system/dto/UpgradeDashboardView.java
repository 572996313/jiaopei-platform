package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * 升级治理三期：监督看板视图（全部指标实时对账计算，latestInspection 为最近一次巡检快照）。
 *
 * @param archiveTotal          迁移档案总数
 * @param archiveViolationCount 违规迁移数
 * @param archiveDestructiveCount 破坏性迁移数
 * @param latestAppVersion      产品最新 app 轨版本（0=档案为空）
 * @param latestCoreVersion     产品最新 core 轨版本（0=档案为空）
 * @param projectTotal          项目台账总数
 * @param activeProjectCount    启用项目数
 * @param laggingProjectCount   滞后项目数（启用项目里落后于产品最新版本）
 * @param openOrderCount        未闭环升级工单数
 * @param overdueOrderCount     超期滞留工单数（滞留超过 14 天）
 * @param ruleTotal             检查规则总数
 * @param ruleDisabledCount     已停用规则数
 * @param seedTableCount        种子表清单条数
 * @param latestInspection      最近一次巡检记录（可为空）
 * @param findings              当前实时发现项
 * @param laggingProjects       滞后项目列表
 * @param openOrders            未闭环升级工单列表
 * @param violationMigrations   违规迁移列表
 */
@Schema(description = "升级治理-监督看板视图")
public record UpgradeDashboardView(
    @Schema(description = "迁移档案总数") int archiveTotal,
    @Schema(description = "违规迁移数") int archiveViolationCount,
    @Schema(description = "破坏性迁移数") int archiveDestructiveCount,
    @Schema(description = "产品最新 app 轨版本") int latestAppVersion,
    @Schema(description = "产品最新 core 轨版本") int latestCoreVersion,
    @Schema(description = "项目台账总数") int projectTotal,
    @Schema(description = "启用项目数") int activeProjectCount,
    @Schema(description = "滞后项目数") int laggingProjectCount,
    @Schema(description = "未闭环升级工单数") int openOrderCount,
    @Schema(description = "超期滞留工单数") int overdueOrderCount,
    @Schema(description = "检查规则总数") int ruleTotal,
    @Schema(description = "已停用规则数") int ruleDisabledCount,
    @Schema(description = "种子表清单条数") int seedTableCount,
    @Schema(description = "最近一次巡检记录") UpgradeInspectionView latestInspection,
    @Schema(description = "当前实时发现项") List<UpgradeFindingView> findings,
    @Schema(description = "滞后项目列表") List<UpgradeProjectLagView> laggingProjects,
    @Schema(description = "未闭环升级工单列表") List<UpgradeOpenOrderView> openOrders,
    @Schema(description = "违规迁移列表") List<UpgradeViolationMigrationView> violationMigrations
) {
}
