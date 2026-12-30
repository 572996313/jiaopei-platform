package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

@Schema(description = "动态单表登记视图")
public record DynamicTableView(
    @Schema(description = "主键ID") Long id,
    @Schema(description = "表编码") String tableCode,
    @Schema(description = "物理表名") String physicalTable,
    @Schema(description = "显示名称") String tableName,
    @Schema(description = "对象类型 TABLE/VIEW_READONLY") String tableKind,
    @Schema(description = "状态 active/disabled") String status,
    @Schema(description = "备注") String remark,
    @Schema(description = "字段数量；物理表结构异常时为 null") Integer columnCount,
    @Schema(description = "物理表结构校验错误；正常时为 null") String schemaError,
    @Schema(description = "创建时间") LocalDateTime createdAt,
    @Schema(description = "更新时间") LocalDateTime updatedAt
) {
}
