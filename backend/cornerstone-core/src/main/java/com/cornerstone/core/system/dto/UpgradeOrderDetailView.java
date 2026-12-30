package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * 升级治理-升级工单详情：工单 + 核对清单明细 + 项目当前偏差台账（核对时的对照输入）。
 *
 * @param order      工单
 * @param items      核对清单明细
 * @param deviations 项目当前偏差登记
 */
@Schema(description = "升级治理-升级工单详情")
public record UpgradeOrderDetailView(
    @Schema(description = "工单") UpgradeOrderView order,
    @Schema(description = "核对清单明细") List<UpgradeOrderItemView> items,
    @Schema(description = "项目当前偏差登记") List<UpgradeDeviationView> deviations
) {
}
