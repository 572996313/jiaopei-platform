package com.cornerstone.core.tenant.dto;

import com.cornerstone.core.common.web.FlexibleLongIdDeserializer;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 新建部门。{@code institutionId} 为空时取当前登录机构；平台管理员可显式指定。
 */
public record DepartmentCreateRequest(
    @JsonDeserialize(using = FlexibleLongIdDeserializer.class)
    Long institutionId,
    @JsonDeserialize(using = FlexibleLongIdDeserializer.class)
    Long parentId,
    @NotBlank(message = "部门编码不能为空")
    @Size(max = 64, message = "部门编码长度不能超过64个字符")
    String deptCode,
    @NotBlank(message = "部门名称不能为空")
    @Size(max = 128, message = "部门名称长度不能超过128个字符")
    String deptName,
    @JsonDeserialize(using = FlexibleLongIdDeserializer.class)
    Long leaderUserId,
    Integer sortNo,
    String status,
    @Size(max = 500, message = "备注长度不能超过500个字符")
    String remark
) {
}
