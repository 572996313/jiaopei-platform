package com.cornerstone.core.system.dto;

import com.cornerstone.core.common.web.FlexibleLongIdDeserializer;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.util.List;

/**
 * 角色授权中某个数据范围维度的保存值。
 *
 * @param dimensionKey 维度标识，由 GET 授权详情原样带回，底座不硬编码具体维度
 * @param scopeLevel   档位：ALL/ORG_AND_BELOW/DEPT/DEPT_AND_BELOW/SELF/RELATED/CUSTOM
 * @param values       仅 CUSTOM 需要；其余档位必须为空
 */
@Schema(description = "角色数据范围保存值")
public record RoleDataScopeUpdate(
    @Schema(description = "数据范围维度标识")
    @NotBlank(message = "数据范围维度不能为空")
    String dimensionKey,
    @Schema(description = "数据范围档位：ALL=企业级；ORG_AND_BELOW=企业及以下级；"
        + "DEPT=部门级；DEPT_AND_BELOW=部门及以下级；SELF=个人级；RELATED=本人关联（按业务关系动态计算）；"
        + "CUSTOM=自定义")
    @NotBlank(message = "数据范围档位不能为空")
    @Pattern(regexp = "ALL|ORG_AND_BELOW|DEPT|DEPT_AND_BELOW|SELF|RELATED|CUSTOM",
        message = "数据范围档位只能是 ALL、ORG_AND_BELOW、DEPT、DEPT_AND_BELOW、SELF、RELATED 或 CUSTOM")
    String scopeLevel,
    @Schema(description = "自定义档的节点ID列表")
    @JsonDeserialize(contentUsing = FlexibleLongIdDeserializer.class)
    List<Long> values
) {
}
