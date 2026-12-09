package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 只允许改显示名称与备注：表编码已被接口路径引用，物理表名换了等于换一张表，
 * 两者创建后都不可修改。
 */
@Schema(description = "动态单表登记更新请求")
public record DynamicTableUpdateRequest(

    @NotBlank(message = "显示名称不能为空")
    @Size(max = 128, message = "显示名称长度不能超过128个字符")
    @Schema(description = "显示名称", requiredMode = Schema.RequiredMode.REQUIRED)
    String tableName,

    @Size(max = 500, message = "备注长度不能超过500个字符")
    @Schema(description = "备注")
    String remark
) {
}
