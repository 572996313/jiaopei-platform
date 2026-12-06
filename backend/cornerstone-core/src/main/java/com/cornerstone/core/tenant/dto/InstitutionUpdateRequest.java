package com.cornerstone.core.tenant.dto;

import com.cornerstone.core.common.web.FlexibleLongIdDeserializer;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 组织架构页的节点编辑请求（整体覆盖可编辑字段）。
 *
 * <p>{@code parentId} 为 null 表示提升为顶级组织；要把节点移到别处就传新上级的 id。
 * 上级不能是自己或自己的下级，Service 会按 org_path 判断并拒绝。</p>
 */
public record InstitutionUpdateRequest(
    @NotBlank(message = "机构名称不能为空")
    @Size(max = 128, message = "机构名称长度不能超过128个字符")
    String orgName,
    @Size(max = 64, message = "机构简称长度不能超过64个字符")
    String shortName,
    @JsonDeserialize(using = FlexibleLongIdDeserializer.class)
    Long parentId,
    @Size(max = 32, message = "组织类型长度不能超过32个字符")
    String orgType,
    Integer sortNo,
    @Size(max = 32, message = "状态长度不能超过32个字符")
    String status,
    @Size(max = 64, message = "联系人长度不能超过64个字符")
    String contactName,
    @Size(max = 32, message = "联系电话长度不能超过32个字符")
    String contactPhone,
    @Size(max = 255, message = "地址长度不能超过255个字符")
    String address,
    @Size(max = 500, message = "备注长度不能超过500个字符")
    String remark
) {
}
