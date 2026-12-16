package com.cornerstone.core.system.dto;

import com.cornerstone.core.common.web.FlexibleLongIdDeserializer;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/**
 * 角色授权保存请求：页面/按钮节点必填；功能ID与数据范围可选。
 *
 * @param featureIds      null=不改动功能授权（兼容旧版前端）；非 null=整组替换
 * @param dataScopes       null=不改动数据范围（兼容旧版前端）；非 null=按传入维度整组替换
 * @param dataScopeScheme  null=不改动方案；空串=清空（跟随端默认）；非空=挂到指定方案
 */
public record RoleMenuUpdateRequest(
    @NotNull(message = "菜单ID列表不能为空")
    @JsonDeserialize(contentUsing = FlexibleLongIdDeserializer.class)
    List<Long> menuIds,
    @JsonDeserialize(contentUsing = FlexibleLongIdDeserializer.class)
    List<Long> featureIds,
    @Valid
    List<RoleDataScopeUpdate> dataScopes,
    String dataScopeScheme
) {

    public RoleMenuUpdateRequest(List<Long> menuIds) {
        this(menuIds, null, null, null);
    }

    public RoleMenuUpdateRequest(List<Long> menuIds, List<RoleDataScopeUpdate> dataScopes) {
        this(menuIds, null, dataScopes, null);
    }
}
