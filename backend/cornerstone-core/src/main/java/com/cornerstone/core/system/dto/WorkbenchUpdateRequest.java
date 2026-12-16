package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;

@Schema(description = "工作台更新请求(编码不可改)")
public record WorkbenchUpdateRequest(
    @NotBlank(message = "工作台名称不能为空") @Size(max = 80, message = "工作台名称长度不能超过80个字符")
    @Schema(description = "工作台名称", requiredMode = Schema.RequiredMode.REQUIRED)
    String workbenchName,

    @Size(max = 500, message = "工作台说明长度不能超过500个字符")
    @Schema(description = "工作台说明") String description,

    @Schema(description = "是否默认工作台") Boolean isDefault,

    @NotBlank(message = "状态不能为空") @Size(max = 16, message = "状态长度不能超过16个字符")
    @Schema(description = "状态 active/disabled", allowableValues = {"active", "disabled"})
    String status,

    @Schema(description = "排序号") Integer sortNo,

    @Size(max = 500, message = "备注长度不能超过500个字符")
    @Schema(description = "备注") String remark,

    @Schema(description = "卡片列表(整体替换)") List<@Valid WorkbenchCardRequest> cards,

    @Schema(description = "绑定的角色ID列表(整体替换)") List<Long> roleIds
) {
}
