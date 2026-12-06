package com.cornerstone.core.tenant.dto;

import com.cornerstone.core.common.web.FlexibleLongIdDeserializer;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 编辑部门（整体覆盖可编辑字段）。部门编码创建后不可修改。
 *
 * <p>{@code institutionId} 为空表示不换所属组织；显式传别的组织表示把部门移到该组织，
 * 只有没有下级部门、也没有用户挂在该部门下时才允许移动。</p>
 */
public record DepartmentUpdateRequest(
    @JsonDeserialize(using = FlexibleLongIdDeserializer.class)
    Long institutionId,
    @NotBlank(message = "部门名称不能为空")
    @Size(max = 128, message = "部门名称长度不能超过128个字符")
    String deptName,
    @JsonDeserialize(using = FlexibleLongIdDeserializer.class)
    Long parentId,
    @JsonDeserialize(using = FlexibleLongIdDeserializer.class)
    Long leaderUserId,
    Integer sortNo,
    String status,
    @Size(max = 500, message = "备注长度不能超过500个字符")
    String remark
) {
}
