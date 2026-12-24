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
 *
 * <p>{@code listResourceCodes} 是通用列表资源绑定；null 表示保持原值（兼容旧界面），
 * 空数组表示清空。</p>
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
    List<String> handlerKeys,
    @Schema(description = "可访问通用列表资源编码列表；null=保持原值，空数组=清空")
    List<String> listResourceCodes
) {

    /** 兼容旧调用方：不传列表资源绑定。 */
    public FeatureSaveRequest(Long pageMenuId, String featureName, String description,
                              Boolean sensitive, Integer sortNo, String status, String remark,
                              List<String> handlerKeys) {
        this(pageMenuId, featureName, description, sensitive, sortNo, status, remark, handlerKeys, null);
    }
}
