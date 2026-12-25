package com.cornerstone.core.auth.dto;

import com.cornerstone.core.common.web.FlexibleLongIdDeserializer;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RoleCreateRequest(
    @NotBlank(message = "角色编码不能为空") @Size(max = 64, message = "角色编码长度不能超过64个字符") String roleCode,
    @NotBlank(message = "角色名称不能为空") @Size(max = 128, message = "角色名称长度不能超过128个字符") String roleName,
    @Size(max = 32, message = "状态长度不能超过32个字符") String status,
    @Size(max = 500, message = "备注长度不能超过500个字符") String remark,
    /** 可选：创建后立即套用的岗位模板ID */
    @JsonDeserialize(using = FlexibleLongIdDeserializer.class) Long templateId
) {
}
