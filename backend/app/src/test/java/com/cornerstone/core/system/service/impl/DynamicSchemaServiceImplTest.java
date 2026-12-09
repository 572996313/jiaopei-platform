package com.cornerstone.core.system.service.impl;

import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.system.dto.DynamicColumnView;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 动态表结构校验：把「登记后通用接口却跑不起来」的情况提前拦在登记这一步。
 */
class DynamicSchemaServiceImplTest {

    private static final Set<String> RESERVED = Set.of(
        "id", "status",
        "created_at", "created_by", "updated_at", "updated_by",
        "enabled_at", "enabled_by", "disabled_at", "disabled_by",
        "deleted", "deleted_at", "deleted_by");

    @Test
    void mapsMysqlTypesToApiTypes() {
        assertEquals("text", DynamicSchemaServiceImpl.dataTypeOf("varchar", "varchar(64)"));
        assertEquals("text", DynamicSchemaServiceImpl.dataTypeOf("longtext", "longtext"));
        assertEquals("number", DynamicSchemaServiceImpl.dataTypeOf("bigint", "bigint"));
        assertEquals("number", DynamicSchemaServiceImpl.dataTypeOf("decimal", "decimal(10,2)"));
        assertEquals("boolean", DynamicSchemaServiceImpl.dataTypeOf("tinyint", "tinyint(1)"));
        assertEquals("number", DynamicSchemaServiceImpl.dataTypeOf("tinyint", "tinyint(4)"));
        assertEquals("date", DynamicSchemaServiceImpl.dataTypeOf("date", "date"));
        assertEquals("datetime", DynamicSchemaServiceImpl.dataTypeOf("datetime", "datetime"));
        assertEquals("unsupported", DynamicSchemaServiceImpl.dataTypeOf("blob", "blob"));
    }

    @Test
    void convertsColumnNameToCamelCase() {
        assertEquals("createdAt", DynamicSchemaServiceImpl.toCamel("created_at"));
        assertEquals("id", DynamicSchemaServiceImpl.toCamel("id"));
        assertEquals("studentName", DynamicSchemaServiceImpl.toCamel("student_name"));
    }

    @Test
    void acceptsCompleteTable() {
        List<DynamicColumnView> columns = completeColumns();
        DynamicSchemaServiceImpl.validateStructure("demo_table", columns);
    }

    @Test
    void rejectsMissingRequiredColumns() {
        List<DynamicColumnView> columns = new ArrayList<>(completeColumns());
        columns.removeIf(column -> "updated_at".equals(column.columnName()));

        BusinessException ex = assertThrows(BusinessException.class,
            () -> DynamicSchemaServiceImpl.validateStructure("demo_table", columns));
        assertTrue(ex.getMessage().contains("缺少必备列"));
        assertTrue(ex.getMessage().contains("updated_at"));
    }

    @Test
    void rejectsNonPrimaryId() {
        List<DynamicColumnView> columns = completeColumns().stream()
            .map(column -> "id".equals(column.columnName())
                ? column(column.columnName(), column.dataType(), false, false)
                : column)
            .toList();

        BusinessException ex = assertThrows(BusinessException.class,
            () -> DynamicSchemaServiceImpl.validateStructure("demo_table", columns));
        assertTrue(ex.getMessage().contains("id 列必须是主键"));
    }

    @Test
    void rejectsNotNullableStatusEventColumn() {
        List<DynamicColumnView> columns = completeColumns().stream()
            .map(column -> "enabled_at".equals(column.columnName())
                ? column(column.columnName(), column.dataType(), false, false)
                : column)
            .toList();

        BusinessException ex = assertThrows(BusinessException.class,
            () -> DynamicSchemaServiceImpl.validateStructure("demo_table", columns));
        assertTrue(ex.getMessage().contains("enabled_at"));
        assertTrue(ex.getMessage().contains("必须允许为空"));
    }

    @Test
    void rejectsUnsafeColumnName() {
        List<DynamicColumnView> columns = new ArrayList<>(completeColumns());
        columns.add(new DynamicColumnView("bad`name", "badName", "bad", "text", "varchar(10)",
            true, false, false, false, 10L, null, null, false, true, true, true, true, true));

        BusinessException ex = assertThrows(BusinessException.class,
            () -> DynamicSchemaServiceImpl.validateStructure("demo_table", columns));
        assertTrue(ex.getMessage().contains("列名只能包含字母、数字和下划线"));
    }

    private static List<DynamicColumnView> completeColumns() {
        List<DynamicColumnView> columns = new ArrayList<>();
        columns.add(column("id", "number", false, true));
        columns.add(column("status", "text", false, false));
        columns.add(column("name", "text", false, false));
        columns.add(column("age", "number", true, false));
        for (String name : List.of("created_at", "created_by", "updated_at", "updated_by",
            "enabled_at", "enabled_by", "disabled_at", "disabled_by",
            "deleted", "deleted_at", "deleted_by")) {
            columns.add(column(name, name.endsWith("_at") ? "datetime" : "number", true, false));
        }
        return columns;
    }

    private static DynamicColumnView column(String name, String dataType,
                                            boolean nullable, boolean primaryKey) {
        boolean reserved = RESERVED.contains(name);
        return new DynamicColumnView(
            name,
            DynamicSchemaServiceImpl.toCamel(name),
            name,
            dataType,
            dataType,
            nullable,
            primaryKey,
            false,
            reserved,
            "text".equals(dataType) ? 64L : null,
            null,
            null,
            reserved,
            true,
            !reserved && "text".equals(dataType),
            true,
            true,
            !reserved);
    }
}
