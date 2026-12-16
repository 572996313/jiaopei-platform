package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "工作台定义视图(含卡片与角色绑定)")
public record WorkbenchView(
    @Schema(description = "主键") Long id,
    @Schema(description = "工作台编码") String workbenchCode,
    @Schema(description = "工作台名称") String workbenchName,
    @Schema(description = "工作台说明") String description,
    @Schema(description = "是否默认工作台") Boolean isDefault,
    @Schema(description = "状态 active/disabled") String status,
    @Schema(description = "排序号") Integer sortNo,
    @Schema(description = "备注") String remark,
    @Schema(description = "卡片列表(按排序号升序)") List<WorkbenchCardView> cards,
    @Schema(description = "绑定的角色ID列表") List<Long> roleIds
) {
}
