package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

/**
 * 批量删除请求。前端按字符串传雪花 ID，避免跨端精度丢失。
 */
@Schema(description = "动态数据批量删除请求")
public record DynamicDataBatchDeleteRequest(
    @NotEmpty(message = "请选择要删除的记录")
    @Schema(description = "记录ID列表", requiredMode = Schema.RequiredMode.REQUIRED)
    List<String> ids
) {
}
