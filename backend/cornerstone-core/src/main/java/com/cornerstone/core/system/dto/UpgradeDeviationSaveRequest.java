package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 升级治理-项目偏差登记保存请求。
 *
 * @param deviationType 偏差类型 SCHEMA/CONFIG/CODE
 * @param targetName    偏差对象（表名/配置项/模块名）
 * @param description   偏差说明
 */
@Schema(description = "升级治理-项目偏差登记保存请求")
public record UpgradeDeviationSaveRequest(
    @Schema(description = "偏差类型(SCHEMA=表结构,CONFIG=配置,CODE=代码)")
    @NotBlank(message = "偏差类型不能为空")
    @Pattern(regexp = "SCHEMA|CONFIG|CODE", message = "偏差类型只能是 SCHEMA/CONFIG/CODE")
    String deviationType,
    @Schema(description = "偏差对象(表名/配置项/模块名)")
    @NotBlank(message = "偏差对象不能为空")
    @Size(max = 191, message = "偏差对象长度不能超过191个字符")
    String targetName,
    @Schema(description = "偏差说明(改了什么、为什么)")
    @Size(max = 500, message = "偏差说明长度不能超过500个字符")
    String description
) {
}
