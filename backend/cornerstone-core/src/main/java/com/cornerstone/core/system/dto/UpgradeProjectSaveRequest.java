package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 升级治理-项目台账保存请求。
 *
 * @param projectCode 项目编码（全局唯一）
 * @param projectName 项目名称
 * @param appVersion  项目当前 app 轨迁移版本
 * @param coreVersion 项目当前 core 轨迁移版本
 * @param status      状态 active/disabled
 * @param remark      备注
 */
@Schema(description = "升级治理-项目台账保存请求")
public record UpgradeProjectSaveRequest(
    @Schema(description = "项目编码(全局唯一)")
    @NotBlank(message = "项目编码不能为空")
    @Size(max = 64, message = "项目编码长度不能超过64个字符")
    String projectCode,
    @Schema(description = "项目名称")
    @NotBlank(message = "项目名称不能为空")
    @Size(max = 128, message = "项目名称长度不能超过128个字符")
    String projectName,
    @Schema(description = "项目当前 app 轨迁移版本(0=未登记)")
    @Min(value = 0, message = "app 轨版本不能为负数")
    Integer appVersion,
    @Schema(description = "项目当前 core 轨迁移版本(0=未登记)")
    @Min(value = 0, message = "core 轨版本不能为负数")
    Integer coreVersion,
    @Schema(description = "状态 active=启用 disabled=停用")
    String status,
    @Schema(description = "备注")
    @Size(max = 500, message = "备注长度不能超过500个字符")
    String remark
) {
}
