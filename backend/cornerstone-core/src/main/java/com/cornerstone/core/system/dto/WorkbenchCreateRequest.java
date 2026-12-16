package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

@Schema(description = "工作台创建请求")
public record WorkbenchCreateRequest(
    @NotBlank(message = "工作台编码不能为空")
    @Pattern(regexp = "^[a-z0-9][a-z0-9-]{0,62}$", message = "工作台编码仅支持小写字母、数字和中划线,且以字母或数字开头")
    @Size(max = 64, message = "工作台编码长度不能超过64个字符")
    @Schema(description = "工作台编码,全局唯一", requiredMode = Schema.RequiredMode.REQUIRED)
    String workbenchCode,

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

    @Schema(description = "卡片列表") List<@Valid WorkbenchCardRequest> cards,

    @Schema(description = "绑定的角色ID列表") List<Long> roleIds
) {
}
