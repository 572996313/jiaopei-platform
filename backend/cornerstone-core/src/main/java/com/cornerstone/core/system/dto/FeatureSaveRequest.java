package com.cornerstone.core.system.dto;

import com.cornerstone.core.common.web.FlexibleLongIdDeserializer;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * 新建/编辑页面功能。接口集合允许为空：纯前端按钮/页面访问也可以作为功能授权，
 * 但不绑定接口的功能不会获得任何接口访问权。
 */
@Schema(description = "页面功能保存请求")
public record FeatureSaveRequest(
    @NotNull(message = "所属页面不能为空")
    @JsonDeserialize(using = FlexibleLongIdDeserializer.class)
    @Schema(description = "所属页面菜单ID")
    Long pageMenuId,
    @NotBlank(message = "功能名称不能为空")
    @Size(max = 128, message = "功能名称长度不能超过128个字符")
    @Schema(description = "功能名称(面向业务人员)")
    String featureName,
    @Size(max = 500, message = "功能说明长度不能超过500个字符")
    @Schema(description = "功能说明")
    String description,
    @Schema(description = "是否敏感操作")
    Boolean sensitive,
    @Schema(description = "排序号")
    Integer sortNo,
    @Schema(description = "状态 active启用/disabled停用")
    String status,
    @Size(max = 500, message = "备注长度不能超过500个字符")
    @Schema(description = "备注")
    String remark,
    @Schema(description = "可访问接口处理器键列表")
    List<String> handlerKeys
) {
}