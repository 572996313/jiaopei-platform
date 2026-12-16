package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "工作台卡片保存请求")
public record WorkbenchCardRequest(
    @NotBlank(message = "卡片键不能为空")
    @Pattern(regexp = "^[a-z0-9][a-z0-9-]{0,62}$", message = "卡片键仅支持小写字母、数字和中划线,且以字母或数字开头")
    @Size(max = 64, message = "卡片键长度不能超过64个字符")
    @Schema(description = "卡片键,同一工作台内唯一", requiredMode = Schema.RequiredMode.REQUIRED)
    String cardKey,

    @NotBlank(message = "卡片名称不能为空") @Size(max = 80, message = "卡片名称长度不能超过80个字符")
    @Schema(description = "卡片名称(展示标题)", requiredMode = Schema.RequiredMode.REQUIRED)
    String cardName,

    @NotBlank(message = "卡片类型不能为空") @Size(max = 32, message = "卡片类型长度不能超过32个字符")
    @Schema(description = "卡片类型(通用能力名:stat/list/timeline/links/kv/bar/line/pie)", requiredMode = Schema.RequiredMode.REQUIRED)
    String cardType,

    @Schema(description = "宽度档 1/2/3/full") String span,

    @Schema(description = "卡片配置 JSON:settings/data/entry", requiredMode = Schema.RequiredMode.REQUIRED)
    String configJson,

    @Schema(description = "排序号") Integer sortNo,

    @Size(max = 16, message = "状态长度不能超过16个字符")
    @Schema(description = "状态 active/disabled") String status,

    @Size(max = 500, message = "备注长度不能超过500个字符")
    @Schema(description = "备注") String remark
) {
}
