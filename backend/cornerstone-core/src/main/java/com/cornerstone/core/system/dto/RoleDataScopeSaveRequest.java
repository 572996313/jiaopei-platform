package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import java.util.List;

/**
 * 角色数据范围的独立保存请求（与页面/按钮授权分开维护）。
 *
 * @param dataScopes      null=不改动数据范围；非 null=按传入维度整组替换
 * @param dataScopeScheme null=不改动方案；空串=清空（跟随端默认）；非空=挂到指定方案
 */
@Schema(description = "角色数据范围保存请求")
public record RoleDataScopeSaveRequest(
    @Valid
    List<RoleDataScopeUpdate> dataScopes,
    String dataScopeScheme
) {
}
