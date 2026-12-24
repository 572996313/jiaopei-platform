package com.cornerstone.core.common.model;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.cornerstone.core.auth.domain.UserAccountEntity;
import com.cornerstone.core.common.exception.BusinessException;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 分页排序白名单应用器的行为守护。
 */
class PageSortSupportTest {

    private static final Map<String, SFunction<UserAccountEntity, ?>> SORTABLE = Map.of(
        "username", UserAccountEntity::getUsername,
        "displayName", UserAccountEntity::getDisplayName,
        "lastLoginAt", UserAccountEntity::getLastLoginAt);

    @BeforeAll
    static void initLambdaCache() {
        // 断言里要把 lambda 解析成列名，必须先注册 TableInfo（生产由 mapper 扫描完成）
        TableInfoHelper.initTableInfo(
            new MapperBuilderAssistant(new MybatisConfiguration(), ""), UserAccountEntity.class);
    }

    private final LambdaQueryWrapper<UserAccountEntity> wrapper = new LambdaQueryWrapper<>();

    private PageQuery query(String sortField, String sortOrder) {
        PageQuery query = new PageQuery();
        query.setSortField(sortField);
        query.setSortOrder(sortOrder);
        return query;
    }

    private PageQuery multiQuery(String sorts) {
        PageQuery query = new PageQuery();
        query.setSorts(sorts);
        return query;
    }

    private String orderBySql() {
        return wrapper.getExpression().getOrderBy().stream()
            .map(segment -> segment.getSqlSegment())
            .collect(Collectors.joining(","));
    }

    @Test
    void 未传排序字段时不追加排序() {
        assertFalse(PageSortSupport.apply(wrapper, query(null, "desc"), SORTABLE, UserAccountEntity::getId));
        assertFalse(PageSortSupport.apply(wrapper, query("  ", null), SORTABLE, UserAccountEntity::getId));

        assertTrue(wrapper.getExpression().getOrderBy().isEmpty());
    }

    @Test
    void 排序列后必须再压一个稳定列() {
        assertTrue(PageSortSupport.apply(wrapper, query("username", "asc"), SORTABLE, UserAccountEntity::getId));

        String sql = orderBySql();
        assertTrue(sql.contains("username"), sql);
        assertTrue(sql.contains("id"), sql);
    }

    @Test
    void 方向缺省为升序() {
        assertTrue(PageSortSupport.apply(wrapper, query("username", null), SORTABLE, UserAccountEntity::getId));

        assertTrue(orderBySql().contains("ASC"), orderBySql());
    }

    @Test
    void 降序大小写不敏感() {
        assertTrue(PageSortSupport.apply(wrapper, query("lastLoginAt", "DESC"), SORTABLE, UserAccountEntity::getId));

        assertTrue(orderBySql().contains("DESC"), orderBySql());
    }

    @Test
    void 白名单外字段报错并列出可选值() {
        BusinessException exception = assertThrows(BusinessException.class,
            () -> PageSortSupport.apply(wrapper, query("passwordHash", "asc"), SORTABLE, UserAccountEntity::getId));

        assertEquals("不支持的排序字段：passwordHash，可选值：displayName、lastLoginAt、username",
            exception.getMessage());
        assertTrue(wrapper.getExpression().getOrderBy().isEmpty());
    }

    @Test
    void 非法排序方向报错() {
        BusinessException exception = assertThrows(BusinessException.class,
            () -> PageSortSupport.apply(wrapper, query("username", "ascending"), SORTABLE, UserAccountEntity::getId));

        assertEquals("排序方向只支持 asc 或 desc，当前值：ascending", exception.getMessage());
    }

    @Test
    void 字符串列版按白名单排序并压稳定列() {
        QueryWrapper<UserAccountEntity> stringWrapper = new QueryWrapper<>();
        Map<String, String> sortable = Map.of("username", "username", "lastLoginAt", "last_login_at");

        assertTrue(PageSortSupport.apply(stringWrapper, query("lastLoginAt", "desc"), sortable, "id"));
        String sql = stringWrapper.getExpression().getOrderBy().stream()
            .map(segment -> segment.getSqlSegment())
            .collect(Collectors.joining(","));
        assertTrue(sql.contains("last_login_at DESC"), sql);
        assertTrue(sql.contains("id ASC"), sql);
    }

    @Test
    void 多列排序按数组顺序生成并压稳定列() {
        assertTrue(PageSortSupport.apply(wrapper, multiQuery("""
            [{"field":"displayName","order":"asc"},{"field":"lastLoginAt","order":"desc"}]
            """), SORTABLE, UserAccountEntity::getId));

        String sql = orderBySql();
        assertTrue(sql.indexOf("display_name ASC") >= 0, sql);
        assertTrue(sql.indexOf("display_name ASC") < sql.indexOf("last_login_at DESC"), sql);
        assertTrue(sql.indexOf("last_login_at DESC") < sql.indexOf("id ASC"), sql);
    }

    @Test
    void 多列排序优先于单列参数() {
        PageQuery query = multiQuery("[{\"field\":\"displayName\",\"order\":\"asc\"}]");
        query.setSortField("username");
        query.setSortOrder("desc");

        assertTrue(PageSortSupport.apply(wrapper, query, SORTABLE, UserAccountEntity::getId));

        String sql = orderBySql();
        assertTrue(sql.contains("display_name ASC"), sql);
        assertFalse(sql.contains("username"), sql);
    }

    @Test
    void 多列排序拒绝白名单外字段() {
        BusinessException exception = assertThrows(BusinessException.class,
            () -> PageSortSupport.apply(wrapper,
                multiQuery("[{\"field\":\"username\",\"order\":\"asc\"},{\"field\":\"passwordHash\",\"order\":\"asc\"}]"),
                SORTABLE, UserAccountEntity::getId));

        assertEquals("不支持的排序字段：passwordHash，可选值：displayName、lastLoginAt、username",
            exception.getMessage());
        assertTrue(wrapper.getExpression().getOrderBy().isEmpty());
    }

    @Test
    void 多列排序拒绝重复字段() {
        BusinessException exception = assertThrows(BusinessException.class,
            () -> PageSortSupport.apply(wrapper,
                multiQuery("[{\"field\":\"username\",\"order\":\"asc\"},{\"field\":\"username\",\"order\":\"desc\"}]"),
                SORTABLE, UserAccountEntity::getId));

        assertEquals("排序字段重复：username", exception.getMessage());
    }

    @Test
    void 多列排序拒绝非法方向() {
        BusinessException exception = assertThrows(BusinessException.class,
            () -> PageSortSupport.apply(wrapper,
                multiQuery("[{\"field\":\"username\",\"order\":\"ascending\"}]"),
                SORTABLE, UserAccountEntity::getId));

        assertEquals("排序方向只支持 asc 或 desc，当前值：ascending", exception.getMessage());
    }

    @Test
    void 多列排序最多五列() {
        String sorts = """
            [
              {"field":"username","order":"asc"},
              {"field":"displayName","order":"asc"},
              {"field":"lastLoginAt","order":"asc"},
              {"field":"username","order":"desc"},
              {"field":"displayName","order":"desc"},
              {"field":"lastLoginAt","order":"desc"}
            ]
            """;
        BusinessException exception = assertThrows(BusinessException.class,
            () -> PageSortSupport.apply(wrapper, multiQuery(sorts), SORTABLE, UserAccountEntity::getId));

        assertEquals("排序最多 5 列，当前 6 列", exception.getMessage());
    }

    @Test
    void 多列排序参数必须是JSON数组() {
        BusinessException exception = assertThrows(BusinessException.class,
            () -> PageSortSupport.apply(wrapper, multiQuery("{\"field\":\"username\"}"),
                SORTABLE, UserAccountEntity::getId));

        assertEquals("排序参数必须是 JSON 数组", exception.getMessage());
    }

    @Test
    void 字符串列版多列排序且稳定列不重复() {
        QueryWrapper<UserAccountEntity> stringWrapper = new QueryWrapper<>();
        Map<String, String> sortable = Map.of("username", "username", "lastLoginAt", "last_login_at", "id", "id");

        assertTrue(PageSortSupport.apply(stringWrapper,
            multiQuery("[{\"field\":\"lastLoginAt\",\"order\":\"desc\"},{\"field\":\"id\",\"order\":\"desc\"}]"),
            sortable, "id"));
        String sql = stringWrapper.getExpression().getOrderBy().stream()
            .map(segment -> segment.getSqlSegment())
            .collect(Collectors.joining(","));
        assertTrue(sql.contains("last_login_at DESC"), sql);
        assertTrue(sql.contains("id DESC"), sql);
        // 稳定列已经在多列排序里，不再追加第二个 id ASC
        assertEquals(2, stringWrapper.getExpression().getOrderBy().size(), sql);
    }

    @Test
    void 字符串列版白名单外字段报错文案与Lambda版一致() {
        QueryWrapper<UserAccountEntity> stringWrapper = new QueryWrapper<>();
        BusinessException exception = assertThrows(BusinessException.class,
            () -> PageSortSupport.apply(stringWrapper, query("passwordHash", "asc"),
                Map.of("username", "username"), "id"));

        assertEquals("不支持的排序字段：passwordHash，可选值：username", exception.getMessage());
        assertTrue(stringWrapper.getExpression().getOrderBy().isEmpty());
    }

    private record Row(String name, Integer age) {
    }

    private static final Map<String, Function<Row, ?>> ROW_SORTABLE = Map.of(
        "name", Row::name,
        "age", Row::age);

    private ConditionQuery conditionQuery(String sortField, String sortOrder, String sorts) {
        ConditionQuery query = new ConditionQuery();
        query.setSortField(sortField);
        query.setSortOrder(sortOrder);
        query.setSorts(sorts);
        return query;
    }

    private List<String> names(List<Row> rows) {
        return rows.stream().map(Row::name).toList();
    }

    @Test
    void 内存排序未传排序参数时保持原顺序() {
        List<Row> rows = Arrays.asList(new Row("b", 2), new Row("a", 1));

        List<Row> sorted = PageSortSupport.sortList(rows, conditionQuery(null, null, null), ROW_SORTABLE);

        assertEquals(List.of("b", "a"), names(sorted));
    }

    @Test
    void 内存排序支持单列升降序且空值始终排最后() {
        List<Row> rows = Arrays.asList(new Row("b", 2), new Row("c", null), new Row("a", 1));

        assertEquals(List.of("a", "b", "c"),
            names(PageSortSupport.sortList(rows, conditionQuery("age", "asc", null), ROW_SORTABLE)));
        assertEquals(List.of("b", "a", "c"),
            names(PageSortSupport.sortList(rows, conditionQuery("age", "desc", null), ROW_SORTABLE)));
    }

    @Test
    void 内存排序多列按数组顺序生效() {
        List<Row> rows = Arrays.asList(
            new Row("b", 1), new Row("a", 2), new Row("c", 1), new Row("d", 2));

        List<Row> sorted = PageSortSupport.sortList(rows,
            conditionQuery(null, null, """
                [{"field":"age","order":"asc"},{"field":"name","order":"desc"}]
                """),
            ROW_SORTABLE);

        assertEquals(List.of("c", "b", "d", "a"), names(sorted));
    }

    @Test
    void 内存排序拒绝白名单外字段() {
        BusinessException exception = assertThrows(BusinessException.class,
            () -> PageSortSupport.sortList(List.of(new Row("a", 1)),
                conditionQuery("passwordHash", "asc", null), ROW_SORTABLE));

        assertEquals("不支持的排序字段：passwordHash，可选值：age、name", exception.getMessage());
    }
}
