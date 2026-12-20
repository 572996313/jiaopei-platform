package com.cornerstone.core.system.dto;

import com.cornerstone.core.common.web.FlexibleLongIdDeserializer;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/** 给角色套用岗位模板的请求。 */
@Schema(description = "套用岗位模板请求")
public record JobTemplateApplyRequest(
    @Schema(description = "岗位模板ID")
    @NotNull(message = "岗位模板不能为空")
    @JsonDeserialize(using = FlexibleLongIdDeserializer.class)
    Long templateId
) {
}
