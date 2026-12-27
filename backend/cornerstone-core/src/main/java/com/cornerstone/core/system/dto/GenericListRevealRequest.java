package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Map;

/**
 * 通用列表单字段明文查看请求。
 *
 * <p>id 用字符串接收，兼容前端雪花大 ID 的字符串形态；params 透传列表页当前的固定请求参数
 * （如 institutionId/campusId/status），用于复算固定过滤与前置校验，避免绕过列表范围查看行。</p>
 */
@Schema(description = "通用列表敏感字段明文查看请求")
public record GenericListRevealRequest(
    @Schema(description = "行主键ID") String id,
    @Schema(description = "要查看明文的字段名（实体属性名）") String field,
    @Schema(description = "机构ID；列表查询带了这个参数时需同步传入") String institutionId,
    @Schema(description = "状态；列表查询带了这个参数时需同步传入") String status,
    @Schema(description = "列表页当前固定请求参数（键值均为字符串），与列表取数同口径") Map<String, String> params
) {
}
