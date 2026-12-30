package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 升级治理三期：种子表清单新增请求。
 *
 * @param tableName   种子表名（小写字母/数字/下划线，统一转小写）
 * @param description 说明
 */
@Schema(description = "升级治理-种子表清单新增请求")
public record UpgradeSeedTableSaveRequest(
    @Schema(description = "种子表名(如 sys_menu)")
    @NotBlank(message = "种子表名不能为空")
    @Size(max = 64, message = "种子表名长度不能超过64个字符")
    @Pattern(regexp = "[A-Za-z][A-Za-z0-9_]*", message = "种子表名只能包含字母、数字、下划线，且以字母开头")
    String tableName,
    @Schema(description = "说明(该表上的行承载哪些项目定制)")
    @Size(max = 500, message = "说明长度不能超过500个字符")
    String description
) {
}
