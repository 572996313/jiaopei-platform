package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "当前用户可用工作台视图(含卡片与本人布局)")
public record WorkbenchMineView(
    @Schema(description = "主键") Long id,
    @Schema(description = "工作台编码") String workbenchCode,
    @Schema(description = "工作台名称") String workbenchName,
    @Schema(description = "工作台说明") String description,
    @Schema(description = "是否默认工作台") Boolean isDefault,
    @Schema(description = "排序号") Integer sortNo,
    @Schema(description = "卡片列表(仅启用的卡片,按排序号升序)") List<WorkbenchCardView> cards,
    @Schema(description = "本人布局 JSON(order/hidden);无自定义时为空串") String layoutJson
) {
}
