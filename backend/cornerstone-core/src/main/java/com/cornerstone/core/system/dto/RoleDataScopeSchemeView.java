package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * 数据范围方案。
 *
 * @param schemeCode    方案编码（创建后不可改）
 * @param appliesPortal 适用端；null=未单独配置的端兜底
 * @param schemeHint    给管理员看的说明，角色授权弹窗原样展示
 * @param dimensionKeys 该方案包含的维度标识
 */
@Schema(description = "角色数据范围方案")
public record RoleDataScopeSchemeView(
    Long id,
    @Schema(description = "方案编码，创建后不可改") String schemeCode,
    @Schema(description = "方案名称") String schemeName,
    @Schema(description = "适用端；null=其他端兜底") String appliesPortal,
    @Schema(description = "给管理员看的说明") String schemeHint,
    @Schema(description = "是否端默认方案") Boolean isDefault,
    @Schema(description = "是否系统内置方案，不允许删除") Boolean isSystem,
    @Schema(description = "状态 active/disabled") String status,
    @Schema(description = "排序") Integer sortOrder,
    @Schema(description = "方案包含的维度标识") List<String> dimensionKeys
) {
}
