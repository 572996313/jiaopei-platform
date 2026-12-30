package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "动态单表登记创建请求")
public record DynamicTableCreateRequest(

    @NotBlank(message = "表编码不能为空")
    @Pattern(regexp = "^[a-z][a-z0-9_-]{0,63}$",
        message = "表编码须以小写字母开头，只能包含小写字母、数字、中划线或下划线，最长 64 位")
    @Schema(description = "表编码，接口路径使用，创建后不可修改，如 customer-follow",
        requiredMode = Schema.RequiredMode.REQUIRED)
    String tableCode,

    @NotBlank(message = "物理表名不能为空")
    @Pattern(regexp = "^[A-Za-z0-9_]{1,64}$",
        message = "物理表名只能包含字母、数字和下划线，最长 64 位")
    @Schema(description = "物理表名，创建后不可修改，如 jp_customer_follow",
        requiredMode = Schema.RequiredMode.REQUIRED)
    String physicalTable,

    @Schema(description = "对象类型；缺省 TABLE。VIEW_READONLY 表示登记的是只读视图："
        + "只作为通用列表的零代码查询通道，要求带出 id 稳定键列，"
        + "不做 13 系统列校验，动态数据接口对它一律拒绝",
        allowableValues = {"TABLE", "VIEW_READONLY"})
    String tableKind,

    @NotBlank(message = "显示名称不能为空")
    @Size(max = 128, message = "显示名称长度不能超过128个字符")
    @Schema(description = "显示名称，如 客户跟进", requiredMode = Schema.RequiredMode.REQUIRED)
    String tableName,

    @Size(max = 500, message = "备注长度不能超过500个字符")
    @Schema(description = "备注")
    String remark
) {
}
