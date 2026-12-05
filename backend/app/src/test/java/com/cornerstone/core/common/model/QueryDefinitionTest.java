package com.cornerstone.core.common.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.cornerstone.core.audit.domain.OperLogEntity;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * 实体注解驱动查询定义：列名推导、值类型绑定、默认序与错误口径。
 *
 * <p>用真实的 OperLogEntity 锁住首个迁移样板的行为；另用测试实体覆盖 TableField 列名
 * 与 BigDecimal 推断。这里只断言 wrapper 片段，不连库。</p>
 */
class QueryDefinitionTest {

    private static final QueryDefinition<OperLogEntity> OPER_LOG_QUERY =
        QueryDefinition.of(OperLogEntity.class);

    @Test
    void 注解推导列名与可查可排能力() {
        assertEquals("created_at", OPER_LOG_QUERY.column("createdAt"));
        assertEquals("username", OPER_LOG_QUERY.column("username"));
        // 未注解字段也能取列名，机构/校区守卫不需要把范围列暴露成可查询字段
        assertEquals("org_id", OPER_LOG_QUERY.column("orgId"));
        assertTrue(OPER_LOG_QUERY.conditionSpecs().containsKey("success"));
        assertTrue(OPER_LOG_QUERY.sortableColumns().containsKey("durationMs"));
        assertFalse(OPER_LOG_QUERY.conditionSpecs().containsKey("orgId"));
        assertFalse(OPER_LOG_QUERY.sortableColumns().containsKey("userAgent"));
    }

    @Test
    void 不存在的字段取列名直接失败() {
        assertThrows(IllegalStateException.class, () -> OPER_LOG_QUERY.column("institutionId"));
    }

    @Test
    void 条件按注解类型绑定并支持日期时间区间() {
        QueryWrapper<OperLogEntity> wrapper = OPER_LOG_QUERY.newWrapper();
        OPER_LOG_QUERY.apply(wrapper, query("""
            [
              {"field":"username","op":"contains","value":"张"},
              {"field":"actionType","op":"in","values":["CREATE","UPDATE"]},
              {"field":"success","op":"eq","value":"true"},
              {"field":"durationMs","op":"gte","value":"100"},
              {"field":"createdAt","op":"gte","value":"2026-01-01 08:00:00"},
              {"field":"createdAt","op":"lte","value":"2026-01-31 23:59:59"}
            ]
            """));

        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("username LIKE"), sql);
        assertTrue(sql.contains("action_type IN"), sql);
        assertTrue(sql.contains("success ="), sql);
        assertTrue(sql.contains("duration_ms >="), sql);
        assertTrue(sql.contains("created_at >="), sql);
        assertTrue(sql.contains("created_at <="), sql);
        assertTrue(wrapper.getParamNameValuePairs().values().stream()
            .anyMatch(value -> value.equals(LocalDateTime.of(2026, 1, 1, 8, 0, 0))));
    }

    @Test
    void 未声明字段返回400() {
        BusinessException exception = assertThrows(BusinessException.class,
            () -> OPER_LOG_QUERY.apply(OPER_LOG_QUERY.newWrapper(),
                query("[{\"field\":\"orgId\",\"op\":\"eq\",\"value\":\"1\"}]")));

        assertEquals(ResultCode.BAD_REQUEST, exception.getResultCode());
        assertTrue(exception.getMessage().contains("不支持的查询字段"));
    }

    @Test
    void 布尔值只接受true和false() {
        BusinessException exception = assertThrows(BusinessException.class,
            () -> OPER_LOG_QUERY.apply(OPER_LOG_QUERY.newWrapper(),
                query("[{\"field\":\"success\",\"op\":\"eq\",\"value\":\"yes\"}]")));

        assertEquals(ResultCode.BAD_REQUEST, exception.getResultCode());
        assertTrue(exception.getMessage().contains("必须是布尔值"), exception.getMessage());
    }

    @Test
    void 时间格式错误返回400且提示格式() {
        BusinessException exception = assertThrows(BusinessException.class,
            () -> OPER_LOG_QUERY.apply(OPER_LOG_QUERY.newWrapper(),
                query("[{\"field\":\"createdAt\",\"op\":\"gte\",\"value\":\"2026/01/01 00:00:00\"}]")));

        assertEquals(ResultCode.BAD_REQUEST, exception.getResultCode());
        assertTrue(exception.getMessage().contains("日期时间"), exception.getMessage());
    }

    @Test
    void 客户端未排序时用默认序并压主键() {
        QueryWrapper<OperLogEntity> wrapper = OPER_LOG_QUERY.newWrapper();
        OPER_LOG_QUERY.apply(wrapper, query(null));

        String sql = orderBySql(wrapper);
        // 未写 defaultSort 时框架回退到 createdAt DESC（来自 BaseEntity），不是 Service 手写
        assertTrue(sql.contains("created_at DESC"), sql);
        assertTrue(sql.contains("id ASC"), sql);
    }

    @Test
    void 注解默认序覆盖框架回退() {
        QueryDefinition<SampleEntity> definition = QueryDefinition.of(SampleEntity.class);
        QueryWrapper<SampleEntity> wrapper = definition.newWrapper();
        definition.apply(wrapper, query(null));

        String sql = orderBySql(wrapper);
        assertTrue(sql.contains("amount ASC"), sql);
        assertTrue(sql.contains("id ASC"), sql);
    }

    @Test
    void 显式defaultSort覆盖注解默认序() {
        QueryDefinition<SampleEntity> definition =
            QueryDefinition.of(SampleEntity.class).defaultSort("amount", false);
        QueryWrapper<SampleEntity> wrapper = definition.newWrapper();
        definition.apply(wrapper, query(null));

        String sql = orderBySql(wrapper);
        assertTrue(sql.contains("amount DESC"), sql);
        assertTrue(sql.contains("id ASC"), sql);
    }

    @Test
    void 无创建时间时回退主键倒序() {
        QueryDefinition<PlainEntity> definition = QueryDefinition.of(PlainEntity.class);
        QueryWrapper<PlainEntity> wrapper = definition.newWrapper();
        definition.apply(wrapper, query(null));

        assertTrue(orderBySql(wrapper).contains("id DESC"), orderBySql(wrapper));
    }

    @Test
    void 多个默认排序字段启动即失败() {
        IllegalStateException exception = assertThrows(IllegalStateException.class,
            () -> QueryDefinition.of(ConflictingSortEntity.class));

        assertTrue(exception.getMessage().contains("只能声明一个默认排序字段"), exception.getMessage());
    }

    @Test
    void 客户端排序优先并压主键() {
        PageQuery query = new PageQuery();
        query.setSortField("durationMs");
        query.setSortOrder("desc");
        QueryWrapper<OperLogEntity> wrapper = OPER_LOG_QUERY.newWrapper();
        OPER_LOG_QUERY.apply(wrapper, query);

        String sql = orderBySql(wrapper);
        assertTrue(sql.contains("duration_ms DESC"), sql);
        assertTrue(sql.contains("id ASC"), sql);
    }

    @Test
    void 白名单外排序字段返回400() {
        PageQuery query = new PageQuery();
        query.setSortField("traceId");
        BusinessException exception = assertThrows(BusinessException.class,
            () -> OPER_LOG_QUERY.apply(OPER_LOG_QUERY.newWrapper(), query));

        assertEquals(ResultCode.BAD_REQUEST, exception.getResultCode());
        assertTrue(exception.getMessage().contains("不支持的排序字段：traceId"), exception.getMessage());
    }

    @Test
    void TableField列名与BigDecimal推断() {
        QueryDefinition<SampleEntity> definition = QueryDefinition.of(SampleEntity.class);
        assertEquals("amount", definition.column("amount"));
        assertFalse(definition.sortableColumns().containsKey("name"), "sortable=false 不应进入排序白名单");

        QueryWrapper<SampleEntity> wrapper = definition.newWrapper();
        definition.apply(wrapper, query("[{\"field\":\"amount\",\"op\":\"eq\",\"value\":\"12.30\"}]"));
        // 参数值在生成 SQL 片段时才落进 paramNameValuePairs
        assertTrue(wrapper.getSqlSegment().contains("amount ="), wrapper.getSqlSegment());
        assertTrue(wrapper.getParamNameValuePairs().values().stream()
            .anyMatch(value -> value.equals(new BigDecimal("12.30"))));
    }

    @Test
    void 预设组合展开为常用操作符() {
        assertEquals(Set.of("eq", "contains"),
            OPER_LOG_QUERY.conditionSpecs().get("username").operators());
        assertEquals(Set.of("eq", "in"),
            OPER_LOG_QUERY.conditionSpecs().get("actionType").operators());
        assertEquals(Set.of("gte", "lte"),
            OPER_LOG_QUERY.conditionSpecs().get("createdAt").operators());
        assertEquals(Set.of("eq"),
            OPER_LOG_QUERY.conditionSpecs().get("success").operators());
    }

    @Test
    void 未配ops时默认精确匹配() {
        QueryDefinition<DefaultOpsEntity> definition = QueryDefinition.of(DefaultOpsEntity.class);

        assertEquals(Set.of("eq"), definition.conditionSpecs().get("name").operators());
    }

    @Test
    void preset与ops同时声明启动即失败() {
        IllegalStateException exception = assertThrows(IllegalStateException.class,
            () -> QueryDefinition.of(ConflictingOpsEntity.class));

        assertTrue(exception.getMessage().contains("preset 与 ops 只能二选一"), exception.getMessage());
    }

    @Test
    void preset同样按值类型校验() {
        IllegalStateException exception = assertThrows(IllegalStateException.class,
            () -> QueryDefinition.of(TextPresetOnNumberEntity.class));

        assertTrue(exception.getMessage().contains("contains 只适用于字符串列"), exception.getMessage());
    }

    private static PageQuery query(String conditions) {
        PageQuery query = new PageQuery();
        query.setConditions(conditions);
        return query;
    }

    private static String orderBySql(QueryWrapper<?> wrapper) {
        return wrapper.getExpression().getOrderBy().stream()
            .map(segment -> segment.getSqlSegment())
            .collect(Collectors.joining(","));
    }

    /** 不标 @TableName：避免被底座基线守护当成真实实体要求建表 */
    static class SampleEntity {

        @TableId
        private Long id;

        @TableField("amount")
        @QueryField(ops = {"eq"}, defaultSort = QueryField.SortOrder.ASC)
        private BigDecimal amount;

        @QueryField(ops = {"eq"}, sortable = false)
        private String name;
    }

    /** 没有 createdAt 的表：框架默认回退主键倒序 */
    static class PlainEntity {

        @TableId
        private Long id;

        private String name;
    }

    /** 不配 ops/preset：默认按 eq，保持最朴素的精确匹配 */
    static class DefaultOpsEntity {

        @TableId
        private Long id;

        @QueryField
        private String name;
    }

    /** preset 与 ops 同时声明：启动期报错，避免两套组合悄悄叠加 */
    static class ConflictingOpsEntity {

        @TableId
        private Long id;

        @QueryField(preset = QueryField.OpsPreset.TEXT, ops = {"eq"})
        private String name;
    }

    /** TEXT 含 contains，标在数字列上应按既有值类型规则启动期失败 */
    static class TextPresetOnNumberEntity {

        @TableId
        private Long id;

        @QueryField(preset = QueryField.OpsPreset.TEXT)
        private Long amount;
    }

    /** 两个字段都声明默认排序：启动期即报错，避免运行期随机按其中一列排 */
    static class ConflictingSortEntity {

        @TableId
        private Long id;

        @QueryField(defaultSort = QueryField.SortOrder.ASC)
        private String name;

        @QueryField(defaultSort = QueryField.SortOrder.DESC)
        private String code;
    }
}
