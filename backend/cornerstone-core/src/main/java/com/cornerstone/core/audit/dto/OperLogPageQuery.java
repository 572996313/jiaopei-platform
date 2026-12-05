package com.cornerstone.core.audit.dto;

import com.cornerstone.core.common.model.PageQuery;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 操作日志分页查询参数。GET /api/system/operlogs 使用。
 *
 * <p>筛选统一走 {@link PageQuery#getConditions()}（字段与操作符见接口 {@code @Operation} 说明），
 * 排序走 {@code sortField/sortOrder}；原先的 username/actionType/portal/... 平铺参数已移除，
 * 避免同一份能力维护两套协议。</p>
 */
@Schema(description = "操作日志分页查询参数")
public class OperLogPageQuery extends PageQuery {
}
