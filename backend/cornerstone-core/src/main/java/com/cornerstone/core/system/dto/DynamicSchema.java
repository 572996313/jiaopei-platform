package com.cornerstone.core.system.dto;

import java.util.List;
import java.util.Optional;

/**
 * 一次取到的物理表结构：列信息 + 按前端字段名/物理列名解析的辅助方法。
 *
 * <p>所有拼进 SQL 的列名都必须先经过这里解析，绝不能让请求参数直接进 SQL。</p>
 */
public record DynamicSchema(
    String physicalTable,
    List<DynamicColumnView> columns
) {

    /** 接口可读写的列（排除 blob/geometry 这类不支持的类型）。 */
    public List<DynamicColumnView> supportedColumns() {
        return columns.stream().filter(DynamicColumnView::supported).toList();
    }

    /** 业务可写列（排除系统托管列）。 */
    public List<DynamicColumnView> writableColumns() {
        return columns.stream().filter(DynamicColumnView::writable).toList();
    }

    /** 关键字搜索候选列。 */
    public List<DynamicColumnView> searchableColumns() {
        return columns.stream().filter(DynamicColumnView::searchable).toList();
    }

    /** 按前端字段名（驼峰）或物理列名解析；解析不到返回 empty。 */
    public Optional<DynamicColumnView> resolve(String key) {
        if (key == null || key.isBlank()) {
            return Optional.empty();
        }
        return supportedColumns().stream()
            .filter(column -> column.prop().equals(key) || column.columnName().equals(key))
            .findFirst();
    }

    /** 物理表是否真的有这一列（含系统托管列）。 */
    public boolean hasColumn(String columnName) {
        return columns.stream().anyMatch(column -> column.columnName().equalsIgnoreCase(columnName));
    }
}
