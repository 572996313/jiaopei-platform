package com.cornerstone.core.system.dto;

import com.cornerstone.core.common.web.FlexibleLongIdDeserializer;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * 岗位模板保存请求。
 *
 * @param templateCode 模板编码（全局唯一）
 * @param templateName 模板名称（岗位名称）
 * @param description  模板说明
 * @param sortNo       排序号
 * @param status       状态 active/disabled
 * @param remark       备注
 * @param menuIds      模板包含的页面/菜单节点ID
 * @param featureIds   模板包含的页面功能ID
 * @param scopes       模板包含的数据范围档位（仅不选节点的档位）
 */
@Schema(description = "岗位模板保存请求")
public record JobTemplateSaveRequest(
    @Schema(description = "模板编码(全局唯一)")
    @NotBlank(message = "模板编码不能为空")
    @Size(max = 64, message = "模板编码长度不能超过64个字符")
    String templateCode,
    @Schema(description = "模板名称(岗位名称)")
    @NotBlank(message = "模板名称不能为空")
    @Size(max = 128, message = "模板名称长度不能超过128个字符")
    String templateName,
    @Schema(description = "模板说明")
    @Size(max = 500, message = "模板说明长度不能超过500个字符")
    String description,
    @Schema(description = "排序号")
    Integer sortNo,
    @Schema(description = "状态 active=启用 disabled=停用")
    @Size(max = 16, message = "状态长度不能超过16个字符")
    String status,
    @Schema(description = "备注")
    @Size(max = 500, message = "备注长度不能超过500个字符")
    String remark,
    @Schema(description = "模板包含的页面/菜单节点ID")
    @JsonDeserialize(contentUsing = FlexibleLongIdDeserializer.class)
    List<Long> menuIds,
    @Schema(description = "模板包含的页面功能ID")
    @JsonDeserialize(contentUsing = FlexibleLongIdDeserializer.class)
    List<Long> featureIds,
    @Schema(description = "模板包含的数据范围档位")
    @Valid
    List<JobTemplateScopeSave> scopes
) {
}
