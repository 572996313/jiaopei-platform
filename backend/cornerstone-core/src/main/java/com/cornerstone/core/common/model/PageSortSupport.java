package com.cornerstone.core.common.model;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;

/**
 * 分页列表的服务端排序支持（单列 sortField/sortOrder，或多列 sorts JSON 数组）。
 *
 * <p>排序字段必须由各接口显式声明白名单（字段名 → 实体 getter），这里只按白名单取列，
 * 任何情况下都不把入参当列名拼进 SQL，因此不存在 order by 注入面。</p>
 *
 * <p>单列仍用 `sortField/sortOrder`；多列用 `sorts`（JSON 数组字符串，最多 5 列），
 * 两者同时出现时以 `sorts` 为准。多列按数组顺序生成 ORDER BY，最后压稳定列。</p>
 */
public final class PageSortSupport {

    private static final String ASC = "asc";

    private static final String DESC = "desc";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** 多列排序上限：超过这个数量的默认排序基本是配置错误，也避免 ORDER BY 过长 */
    private static final int MAX_SORT_COLUMNS = 5;

    private PageSortSupport() {
    }

    /**
     * 按查询参数里的 sortField/sortOrder 追加排序。
     *
     * @param sortable     本接口允许排序的字段白名单,键为前端字段名
     * @param stableColumn 次级排序列(通常是主键):排序列往往不唯一,不兜底会导致翻页重复或漏行
     * @return true 表示已应用动态排序,调用方不要再追加默认排序;false 表示未传 sortField,调用方沿用各自的默认排序
     */
    public static <T> boolean apply(LambdaQueryWrapper<T> wrapper,
                                    ListQuery query,
                                    Map<String, SFunction<T, ?>> sortable,
                                    SFunction<T, ?> stableColumn) {
        List<SortItem> sorts = parseSorts(query);
        if (!sorts.isEmpty()) {
            // 先全部解析完再落 ORDER BY：任何一列不合法都不留下半截排序
            List<SortColumn<T>> columns = new ArrayList<>(sorts.size());
            for (SortItem item : sorts) {
                SFunction<T, ?> column = sortable.get(item.field());
                if (column == null) {
                    throw unsupportedField(item.field(), sortable.keySet());
                }
                columns.add(new SortColumn<>(column, item.ascending()));
            }
            for (SortColumn<T> column : columns) {
                wrapper.orderBy(true, column.ascending(), column.column());
            }
            wrapper.orderBy(true, true, stableColumn);
            return true;
        }
        String field = trimToNull(query.getSortField());
        if (field == null) {
            return false;
        }
        SFunction<T, ?> column = sortable.get(field);
        if (column == null) {
            throw unsupportedField(field, sortable.keySet());
        }
        boolean ascending = isAscending(query.getSortOrder());
        wrapper.orderBy(true, ascending, column);
        wrapper.orderBy(true, true, stableColumn);
        return true;
    }

    /**
     * 字符串列名版：供注解驱动的 {@link QueryDefinition} 使用，列名来自实体注解而非入参。
     */
    public static <T> boolean apply(QueryWrapper<T> wrapper,
                                    ListQuery query,
                                    Map<String, String> sortable,
                                    String stableColumn) {
        List<SortItem> sorts = parseSorts(query);
        if (!sorts.isEmpty()) {
            List<ResolvedColumn> columns = new ArrayList<>(sorts.size());
            Set<String> appliedColumns = new HashSet<>();
            for (SortItem item : sorts) {
                String column = sortable.get(item.field());
                if (column == null) {
                    throw unsupportedField(item.field(), sortable.keySet());
                }
                columns.add(new ResolvedColumn(column, item.ascending()));
                appliedColumns.add(column);
            }
            for (ResolvedColumn column : columns) {
                wrapper.orderBy(true, column.ascending(), column.column());
            }
            // 稳定列已经在多列排序里时不重复追加;否则补一个 ASC 兜底,保证翻页不重不漏
            if (stableColumn != null && !appliedColumns.contains(stableColumn)) {
                wrapper.orderBy(true, true, stableColumn);
            }
            return true;
        }
        String field = trimToNull(query.getSortField());
        if (field == null) {
            return false;
        }
        String column = sortable.get(field);
        if (column == null) {
            throw unsupportedField(field, sortable.keySet());
        }
        boolean ascending = isAscending(query.getSortOrder());
        wrapper.orderBy(true, ascending, column);
        if (stableColumn != null) {
            wrapper.orderBy(true, true, stableColumn);
        }
        return true;
    }

    /**
     * 内存视图排序：协议、白名单校验与报错文案与 SQL 排序完全一致，供字典/编号规则这类
     * 由多表拼装、无法直接 ORDER BY 的数组接口使用。未传排序参数时保持调用方原有顺序。
     */
    public static <T> List<T> sortList(List<T> items,
                                       ListQuery query,
                                       Map<String, Function<T, ?>> sortable) {
        List<SortItem> sorts = parseSorts(query);
        if (sorts.isEmpty()) {
            String field = trimToNull(query.getSortField());
            if (field == null) {
                return items;
            }
            sorts = List.of(new SortItem(field, isAscending(query.getSortOrder())));
        }
        // 先全部解析完再排序：任何一列不合法都不留下半截排序
        List<SortKey<T>> keys = new ArrayList<>(sorts.size());
        for (SortItem item : sorts) {
            Function<T, ?> extractor = sortable.get(item.field());
            if (extractor == null) {
                throw unsupportedField(item.field(), sortable.keySet());
            }
            keys.add(new SortKey<>(extractor, item.ascending()));
        }
        List<T> sorted = new ArrayList<>(items);
        sorted.sort((left, right) -> {
            for (SortKey<T> key : keys) {
                Object leftValue = key.extractor().apply(left);
                Object rightValue = key.extractor().apply(right);
                // 空值统一排最后，不随升降序翻面
                if (leftValue == null || rightValue == null) {
                    if (leftValue == rightValue) {
                        continue;
                    }
                    return leftValue == null ? 1 : -1;
                }
                int compared = compareValues(leftValue, rightValue);
                if (compared != 0) {
                    return key.ascending() ? compared : -compared;
                }
            }
            return 0;
        });
        return sorted;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static int compareValues(Object left, Object right) {
        return ((Comparable) left).compareTo(right);
    }

    /**
     * 解析多列排序参数。字段是否存在、是否在白名单内由调用方按各自的列类型解析；
     * 这里只做结构、数量、重复字段与方向的校验。
     */
    private static List<SortItem> parseSorts(ListQuery query) {
        String json = trimToNull(query.getSorts());
        if (json == null) {
            return List.of();
        }
        JsonNode array;
        try {
            array = MAPPER.readTree(json);
        } catch (Exception exception) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "排序参数不是合法的 JSON：" + exception.getMessage());
        }
        if (array == null || !array.isArray()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "排序参数必须是 JSON 数组");
        }
        if (array.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "排序参数不能为空数组");
        }
        if (array.size() > MAX_SORT_COLUMNS) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "排序最多 " + MAX_SORT_COLUMNS + " 列，当前 " + array.size() + " 列");
        }
        List<SortItem> items = new ArrayList<>(array.size());
        Set<String> fields = new LinkedHashSet<>();
        for (JsonNode node : array) {
            if (node == null || !node.isObject()) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "排序参数的每一项必须是对象");
            }
            String field = text(node.get("field"));
            if (field == null) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "排序项缺少 field");
            }
            if (!fields.add(field)) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "排序字段重复：" + field);
            }
            items.add(new SortItem(field, isAscending(text(node.get("order")))));
        }
        return items;
    }

    private static String text(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        String value = node.asText();
        return value == null || value.isBlank() ? null : value.trim();
    }

    private record SortItem(String field, boolean ascending) {
    }

    private record SortColumn<T>(SFunction<T, ?> column, boolean ascending) {
    }

    private record ResolvedColumn(String column, boolean ascending) {
    }

    private record SortKey<T>(Function<T, ?> extractor, boolean ascending) {
    }

    private static BusinessException unsupportedField(String field, Collection<String> options) {
        return new BusinessException(ResultCode.BAD_REQUEST,
            "不支持的排序字段：" + field + "，可选值：" + String.join("、", new TreeSet<>(options)));
    }

    private static boolean isAscending(String sortOrder) {
        String order = trimToNull(sortOrder);
        if (order == null || ASC.equalsIgnoreCase(order)) {
            return true;
        }
        if (DESC.equalsIgnoreCase(order)) {
            return false;
        }
        throw new BusinessException(ResultCode.BAD_REQUEST, "排序方向只支持 asc 或 desc，当前值：" + order);
    }

    private static String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
