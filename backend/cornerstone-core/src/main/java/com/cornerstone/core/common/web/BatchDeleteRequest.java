package com.cornerstone.core.common.web;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * 批量删除请求：一次提交要删除的主键集合。
 *
 * <p>ids 走 {@link FlexibleLongIdDeserializer}，兼容前端把雪花 id 序列化成字符串；
 * 单次上限 200（当前列表每页最多 100 且翻页会清空勾选，200 留余量）。
 * 服务层逐条复用单删的权限/机构/引用守卫，任一失败整批回滚。</p>
 */
public record BatchDeleteRequest(
    @NotEmpty(message = "请选择要删除的记录")
    @Size(max = 200, message = "单次最多删除 200 条记录")
    @JsonDeserialize(contentUsing = FlexibleLongIdDeserializer.class)
    List<@NotNull(message = "记录ID不能为空") Long> ids
) {
}
