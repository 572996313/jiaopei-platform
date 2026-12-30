package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 升级治理-新建升级工单请求：选项目与目标版本，系统按版本区间从迁移档案生成核对清单。
 *
 * @param projectId         项目ID
 * @param targetAppVersion  目标 app 轨版本
 * @param targetCoreVersion 目标 core 轨版本
 * @param remark            备注
 */
@Schema(description = "升级治理-新建升级工单请求")
public record UpgradeOrderCreateRequest(
    @Schema(description = "项目ID")
    @NotNull(message = "项目不能为空")
    Long projectId,
    @Schema(description = "目标 app 轨版本")
    @NotNull(message = "目标 app 轨版本不能为空")
    @Min(value = 0, message = "目标 app 轨版本不能为负数")
    Integer targetAppVersion,
    @Schema(description = "目标 core 轨版本")
    @NotNull(message = "目标 core 轨版本不能为空")
    @Min(value = 0, message = "目标 core 轨版本不能为负数")
    Integer targetCoreVersion,
    @Schema(description = "备注")
    @Size(max = 500, message = "备注长度不能超过500个字符")
    String remark
) {
}
