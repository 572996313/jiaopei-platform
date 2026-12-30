package com.cornerstone.core.common.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.cornerstone.core.audit.domain.OperLogEntity;
import com.cornerstone.core.auth.domain.RoleEntity;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.model.QueryConditionSupport.ValueType;
import com.cornerstone.core.system.domain.entity.SystemConfigEntity;
import com.cornerstone.module.education.domain.entity.CourseEntity;
import com.cornerstone.module.education.domain.entity.StudentEntity;
import com.cornerstone.module.education.domain.entity.StudentParentEntity;
import com.cornerstone.module.education.domain.entity.TeacherEntity;
import com.cornerstone.module.organization.domain.entity.TimeSlotEntity;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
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

    @org.junit.jupiter.api.BeforeAll
    static void initSensitiveCipher() {
        com.cornerstone.support.SensitiveCipherTestSupport.install();
    }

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
    void 底座列表迁移后保留原默认序() {
        // 角色原默认序：role_code ASC；注解迁移后不能再退回 createdAt DESC
        QueryDefinition<RoleEntity> roleQuery = QueryDefinition.of(RoleEntity.class);
        QueryWrapper<RoleEntity> roleWrapper = roleQuery.newWrapper();
        roleQuery.apply(roleWrapper, query(null));
        assertTrue(orderBySql(roleWrapper).contains("role_code ASC"), orderBySql(roleWrapper));

        // 系统参数原默认序：sort_order ASC, config_key ASC；稳定列承接第二排序键
        QueryDefinition<SystemConfigEntity> configQuery =
            QueryDefinition.of(SystemConfigEntity.class)
                .defaultSort("sortOrder", true)
                .stableSort("configKey");
        QueryWrapper<SystemConfigEntity> configWrapper = configQuery.newWrapper();
        configQuery.apply(configWrapper, query(null));
        String configSql = orderBySql(configWrapper);
        assertTrue(configSql.contains("sort_order ASC"), configSql);
        assertTrue(configSql.contains("config_key ASC"), configSql);
    }

    @Test
    void 继承BaseEntity的实体默认开放创建时间查询() {
        QueryDefinition<RoleEntity> definition = QueryDefinition.of(RoleEntity.class);

        assertTrue(definition.conditionSpecs().containsKey("createdAt"));
        assertEquals(Set.of("gte", "lte"), definition.conditionSpecs().get("createdAt").operators());
        assertTrue(definition.sortableColumns().containsKey("createdAt"));
    }

    @Test
    void 关键字候选集只来自keyword为true的字段() {
        QueryDefinition<SystemConfigEntity> definition = QueryDefinition.of(SystemConfigEntity.class);

        assertEquals(Set.of("configKey", "displayName", "description"),
            definition.keywordColumns().keySet());
        // sortable=false 的 description 不进入排序白名单，但仍可参与关键字匹配
        assertFalse(definition.sortableColumns().containsKey("description"));
    }

    @Test
    void 关键字默认匹配全部候选字段() {
        QueryDefinition<SystemConfigEntity> definition = QueryDefinition.of(SystemConfigEntity.class);
        QueryWrapper<SystemConfigEntity> wrapper = definition.newWrapper();
        PageQuery query = new PageQuery();

        assertTrue(definition.applyKeyword(wrapper, " 参数 ", query.getKeywordFields()));
        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("config_key LIKE"), sql);
        assertTrue(sql.contains("display_name LIKE"), sql);
        assertTrue(sql.contains("description LIKE"), sql);
        assertTrue(sql.contains("OR"), sql);
        assertTrue(wrapper.getParamNameValuePairs().values().contains("%参数%"));
    }

    @Test
    void 关键字字段可由配置收窄() {
        QueryDefinition<SystemConfigEntity> definition = QueryDefinition.of(SystemConfigEntity.class);
        QueryWrapper<SystemConfigEntity> wrapper = definition.newWrapper();
        PageQuery query = new PageQuery();
        query.setKeywordFields("[\"configKey\",\"displayName\"]");

        assertTrue(definition.applyKeyword(wrapper, "abc", query.getKeywordFields()));
        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("config_key LIKE"), sql);
        assertTrue(sql.contains("display_name LIKE"), sql);
        assertFalse(sql.contains("description LIKE"), sql);
    }

    @Test
    void 关键字字段越界返回400() {
        QueryDefinition<SystemConfigEntity> definition = QueryDefinition.of(SystemConfigEntity.class);
        PageQuery query = new PageQuery();
        query.setKeywordFields("[\"configValue\"]");

        BusinessException exception = assertThrows(BusinessException.class,
            () -> definition.applyKeyword(definition.newWrapper(), "abc", query.getKeywordFields()));

        assertEquals(ResultCode.BAD_REQUEST, exception.getResultCode());
        assertTrue(exception.getMessage().contains("不支持的关键字匹配字段：configValue"),
            exception.getMessage());
        assertTrue(exception.getMessage().contains("configKey"), exception.getMessage());
    }

    @Test
    void 关键字字段空数组返回400() {
        QueryDefinition<SystemConfigEntity> definition = QueryDefinition.of(SystemConfigEntity.class);
        PageQuery query = new PageQuery();
        query.setKeywordFields("[]");

        BusinessException exception = assertThrows(BusinessException.class,
            () -> definition.applyKeyword(definition.newWrapper(), "abc", query.getKeywordFields()));

        assertEquals(ResultCode.BAD_REQUEST, exception.getResultCode());
        assertTrue(exception.getMessage().contains("不能为空数组"), exception.getMessage());
    }

    @Test
    void 未声明关键字候选集时不追加条件() {
        QueryDefinition<PlainEntity> definition = QueryDefinition.of(PlainEntity.class);
        QueryWrapper<PlainEntity> wrapper = definition.newWrapper();

        assertFalse(definition.applyKeyword(wrapper, "abc", null));
        assertEquals("", wrapper.getSqlSegment());
    }

    @Test
    void keyword为true但操作符不含contains启动即失败() {
        IllegalStateException exception = assertThrows(IllegalStateException.class,
            () -> QueryDefinition.of(KeywordWithoutContainsEntity.class));

        assertTrue(exception.getMessage().contains("keyword=true"), exception.getMessage());
    }

    @Test
    void 多列默认排序按声明顺序生成() {
        QueryDefinition<ParentLikeEntity> definition =
            QueryDefinition.of(ParentLikeEntity.class)
                .defaultSorts(
                    new QueryDefinition.SortKey("studentId", true),
                    new QueryDefinition.SortKey("isPrimary", false));

        QueryWrapper<ParentLikeEntity> wrapper = definition.newWrapper();
        definition.apply(wrapper, query(null));

        assertEquals("student_id ASC,is_primary DESC,id ASC", orderBySql(wrapper));
    }

    @Test
    void 稳定列已在默认序里时不重复追加() {
        // 家长列表原默认序自带 id ASC：稳定列不能再补一遍，否则 ORDER BY 出现两次 id
        QueryDefinition<ParentLikeEntity> definition =
            QueryDefinition.of(ParentLikeEntity.class)
                .defaultSorts(
                    new QueryDefinition.SortKey("studentId", true),
                    new QueryDefinition.SortKey("isPrimary", false),
                    new QueryDefinition.SortKey("id", true));

        QueryWrapper<ParentLikeEntity> wrapper = definition.newWrapper();
        definition.apply(wrapper, query(null));

        String sql = orderBySql(wrapper);
        assertEquals("student_id ASC,is_primary DESC,id ASC", sql);
        // student_id 本身以 id 结尾，不能用字符串包含判断，按 ORDER BY 段数确认 id 只出现一次
        assertEquals(3, wrapper.getExpression().getOrderBy().size(), sql);
    }

    @Test
    void 客户端排序优先于多列默认序() {
        QueryDefinition<ParentLikeEntity> definition =
            QueryDefinition.of(ParentLikeEntity.class)
                .defaultSorts(
                    new QueryDefinition.SortKey("studentId", true),
                    new QueryDefinition.SortKey("isPrimary", false));

        PageQuery pageQuery = new PageQuery();
        pageQuery.setSortField("parentName");
        pageQuery.setSortOrder("desc");
        QueryWrapper<ParentLikeEntity> wrapper = definition.newWrapper();
        definition.apply(wrapper, pageQuery);

        String sql = orderBySql(wrapper);
        assertTrue(sql.startsWith("parent_name DESC"), sql);
        assertTrue(sql.contains("id ASC"), sql);
        assertFalse(sql.contains("student_id"), sql);
    }

    @Test
    void 单列defaultSort替换整组默认序() {
        QueryDefinition<ParentLikeEntity> definition =
            QueryDefinition.of(ParentLikeEntity.class)
                .defaultSorts(
                    new QueryDefinition.SortKey("studentId", true),
                    new QueryDefinition.SortKey("isPrimary", false))
                .defaultSort("parentName", true);

        QueryWrapper<ParentLikeEntity> wrapper = definition.newWrapper();
        definition.apply(wrapper, query(null));

        assertEquals("parent_name ASC,id ASC", orderBySql(wrapper));
    }

    @Test
    void 默认排序属性不存在时立即失败() {
        QueryDefinition<ParentLikeEntity> definition = QueryDefinition.of(ParentLikeEntity.class);

        assertThrows(IllegalStateException.class,
            () -> definition.defaultSorts(new QueryDefinition.SortKey("notExists", true)));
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

    @Test
    void 教务主列表默认序与范围列不可查() {
        // 课程：机构 → 分类 → 编码，再压主键
        QueryDefinition<CourseEntity> courseQuery =
            QueryDefinition.of(CourseEntity.class)
                .defaultSorts(
                    new QueryDefinition.SortKey("institutionId", true),
                    new QueryDefinition.SortKey("categoryId", true),
                    new QueryDefinition.SortKey("courseCode", true));
        QueryWrapper<CourseEntity> courseWrapper = courseQuery.newWrapper();
        courseQuery.apply(courseWrapper, query(null));
        assertEquals("institution_id ASC,category_id ASC,course_code ASC,id ASC",
            orderBySql(courseWrapper));
        assertFalse(courseQuery.conditionSpecs().containsKey("institutionId"), "机构范围不能由客户端指定");

        // 教师：机构 → 校区 → 编码，再压主键；可空校区列不进入可查字段
        QueryDefinition<TeacherEntity> teacherQuery =
            QueryDefinition.of(TeacherEntity.class)
                .defaultSorts(
                    new QueryDefinition.SortKey("institutionId", true),
                    new QueryDefinition.SortKey("campusId", true),
                    new QueryDefinition.SortKey("teacherCode", true));
        QueryWrapper<TeacherEntity> teacherWrapper = teacherQuery.newWrapper();
        teacherQuery.apply(teacherWrapper, query(null));
        assertEquals("institution_id ASC,campus_id ASC,teacher_code ASC,id ASC",
            orderBySql(teacherWrapper));
        assertFalse(teacherQuery.conditionSpecs().containsKey("campusId"), "校区范围由守卫决定");

        // 学员：机构 → 学号，再压主键
        QueryDefinition<StudentEntity> studentQuery =
            QueryDefinition.of(StudentEntity.class)
                .defaultSorts(
                    new QueryDefinition.SortKey("institutionId", true),
                    new QueryDefinition.SortKey("studentNo", true));
        QueryWrapper<StudentEntity> studentWrapper = studentQuery.newWrapper();
        studentQuery.apply(studentWrapper, query(null));
        assertEquals("institution_id ASC,student_no ASC,id ASC", orderBySql(studentWrapper));
        assertFalse(studentQuery.conditionSpecs().containsKey("institutionId"), "机构范围不能由客户端指定");

        // 家长：学员 → 主联系人优先 → 主键，主键已在默认序里不再重复追加
        QueryDefinition<StudentParentEntity> parentQuery =
            QueryDefinition.of(StudentParentEntity.class)
                .defaultSorts(
                    new QueryDefinition.SortKey("studentId", true),
                    new QueryDefinition.SortKey("isPrimary", false),
                    new QueryDefinition.SortKey("id", true));
        QueryWrapper<StudentParentEntity> parentWrapper = parentQuery.newWrapper();
        parentQuery.apply(parentWrapper, query(null));
        assertEquals("student_id ASC,is_primary DESC,id ASC", orderBySql(parentWrapper));
        assertEquals(3, parentWrapper.getExpression().getOrderBy().size());
    }

    @Test
    void 聚合统计按实体列与请求下标生成SELECT片段() {
        List<QueryDefinition.AggregateSpec> specs = OPER_LOG_QUERY.parseAggregates("""
            [{"field":"durationMs","op":"avg"},{"field":"id","op":"sum"}]
            """);

        assertEquals(2, specs.size());
        assertEquals("durationMs", specs.get(0).field());
        assertEquals("avg", specs.get(0).op());
        assertEquals("duration_ms", specs.get(0).column());
        assertEquals("agg_0", specs.get(0).alias());
        assertEquals("id", specs.get(1).field());
        assertEquals("agg_1", specs.get(1).alias());

        QueryWrapper<OperLogEntity> wrapper = OPER_LOG_QUERY.newWrapper();
        assertTrue(OPER_LOG_QUERY.applyAggregates(wrapper, specs));
        String sql = wrapper.getSqlSelect();
        // 列名只来自实体元数据，别名由服务端下标生成，客户端字段名不进 SQL
        assertEquals("AVG(duration_ms) AS agg_0,SUM(id) AS agg_1", sql);
    }

    @Test
    void 聚合统计缺省按合计且允许大写() {
        List<QueryDefinition.AggregateSpec> specs =
            OPER_LOG_QUERY.parseAggregates("[{\"field\":\"durationMs\",\"op\":\"AVG\"}]");

        assertEquals("avg", specs.get(0).op());
        // 不写 op 时缺省 sum（合计是列表底栏最常见的诉求）
        assertEquals("sum",
            OPER_LOG_QUERY.parseAggregates("[{\"field\":\"durationMs\"}]").get(0).op());
    }

    @Test
    void 聚合统计空参数不追加SELECT() {
        assertTrue(OPER_LOG_QUERY.parseAggregates(null).isEmpty());
        assertTrue(OPER_LOG_QUERY.parseAggregates("  ").isEmpty());

        QueryWrapper<OperLogEntity> wrapper = OPER_LOG_QUERY.newWrapper();
        assertFalse(OPER_LOG_QUERY.applyAggregates(wrapper, List.of()));
        assertNull(wrapper.getSqlSelect());
    }

    @Test
    void 聚合统计字段配错返回400并列出可选字段() {
        BusinessException exception = assertThrows(BusinessException.class,
            () -> OPER_LOG_QUERY.parseAggregates("[{\"field\":\"institutionId\",\"op\":\"avg\"}]"));

        assertEquals(ResultCode.BAD_REQUEST, exception.getResultCode());
        assertTrue(exception.getMessage().contains("不支持的统计字段：institutionId"), exception.getMessage());
        assertTrue(exception.getMessage().contains("durationMs"), exception.getMessage());
    }

    @Test
    void 聚合统计方式拼错返回400() {
        BusinessException exception = assertThrows(BusinessException.class,
            () -> OPER_LOG_QUERY.parseAggregates("[{\"field\":\"durationMs\",\"op\":\"average\"}]"));

        assertEquals(ResultCode.BAD_REQUEST, exception.getResultCode());
        assertTrue(exception.getMessage().contains("不支持的统计方式：average"), exception.getMessage());
    }

    @Test
    void 聚合统计字段重复返回400() {
        BusinessException exception = assertThrows(BusinessException.class,
            () -> OPER_LOG_QUERY.parseAggregates("""
                [{"field":"durationMs","op":"sum"},{"field":"durationMs","op":"avg"}]
                """));

        assertEquals(ResultCode.BAD_REQUEST, exception.getResultCode());
        assertTrue(exception.getMessage().contains("聚合统计字段重复"), exception.getMessage());
    }

    @Test
    void 聚合统计非数组返回400() {
        BusinessException exception = assertThrows(BusinessException.class,
            () -> OPER_LOG_QUERY.parseAggregates("{\"field\":\"durationMs\"}"));

        assertEquals(ResultCode.BAD_REQUEST, exception.getResultCode());
        assertTrue(exception.getMessage().contains("必须是 JSON 数组"), exception.getMessage());
    }

    /** 整表开放：普通持久化列自动可查，范围列/删除标识/敏感命名/显式排除列不开放 */
    @Test
    void 整表开放自动推断普通列并跳过范围与敏感列() {
        QueryDefinition<TimeSlotEntity> slots = QueryDefinition.open(TimeSlotEntity.class);

        assertEquals(Set.of("eq", "ne", "contains", "in", "isnull", "isnotnull"),
            slots.conditionSpecs().get("slotName").operators());
        assertEquals(Set.of("eq", "ne", "gt", "gte", "lt", "lte", "in", "isnull", "isnotnull"),
            slots.conditionSpecs().get("weekday").operators());
        assertEquals(ValueType.LOCAL_TIME, slots.conditionSpecs().get("startTime").valueType());
        assertTrue(slots.conditionSpecs().containsKey("templateId"));
        assertTrue(slots.sortableColumns().containsKey("weekday"));
        // 机构是底座范围列、校区由业务实体标 @QueryField(ignore=true)，客户端都不能按它筛选；列名仍可取到
        assertFalse(slots.conditionSpecs().containsKey("institutionId"));
        assertFalse(slots.conditionSpecs().containsKey("campusId"));
        assertFalse(slots.sortableColumns().containsKey("institutionId"));
        assertEquals("institution_id", slots.column("institutionId"));
        assertFalse(slots.conditionSpecs().containsKey("deleted"));
        assertFalse(slots.conditionSpecs().containsKey("id"));

        // 同一实体的白名单式定义不受影响：仍然只开放 @QueryField 字段
        QueryDefinition<TimeSlotEntity> whitelist = QueryDefinition.of(TimeSlotEntity.class);
        assertTrue(whitelist.conditionSpecs().containsKey("createdAt"));
        assertFalse(whitelist.conditionSpecs().containsKey("slotName"));
    }

    @Test
    void 整表开放按注解细化并排除显式忽略项() {
        QueryDefinition<OpenTableEntity> definition = QueryDefinition.open(OpenTableEntity.class);

        // 敏感命名兜底、@QueryField(ignore=true)、逻辑删除列、无法推断类型的列都不开放
        assertFalse(definition.conditionSpecs().containsKey("passwordHash"));
        assertFalse(definition.conditionSpecs().containsKey("internalNote"));
        assertFalse(definition.conditionSpecs().containsKey("deleted"));
        assertFalse(definition.conditionSpecs().containsKey("tags"));
        // 标了注解的字段：preset 收窄操作符、可改名、sortable 照生效
        assertEquals(Set.of("contains"), definition.conditionSpecs().get("remark").operators());
        assertTrue(definition.sortableColumns().containsKey("remark"));
        assertFalse(definition.sortableColumns().containsKey("displayName"));
        // 只改了前端字段名的注解仍沿用类型推断的操作符，而不是退化成只有 eq
        assertEquals(Set.of("eq", "ne", "contains", "in", "isnull", "isnotnull"),
            definition.conditionSpecs().get("displayName").operators());
    }

    @Test
    void 整表开放支持空值判断与时间区间条件() {
        QueryDefinition<TimeSlotEntity> definition = QueryDefinition.open(TimeSlotEntity.class);
        QueryWrapper<TimeSlotEntity> wrapper = definition.newWrapper();
        definition.apply(wrapper, query("""
            [
              {"field":"templateId","op":"isNull"},
              {"field":"weekday","op":"lte","value":"7"},
              {"field":"startTime","op":"gte","value":"08:00:00"},
              {"field":"remark","op":"isNotNull"}
            ]
            """));

        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("template_id IS NULL"), sql);
        assertTrue(sql.contains("weekday <="), sql);
        assertTrue(sql.contains("start_time >="), sql);
        assertTrue(sql.contains("remark IS NOT NULL"), sql);
        assertTrue(wrapper.getParamNameValuePairs().values().contains(LocalTime.of(8, 0)),
            "时间条件必须绑定为 LocalTime：" + wrapper.getParamNameValuePairs().values());
    }

    private static PageQuery query(String conditions) {
        PageQuery query = new PageQuery();
        query.setConditions(conditions);
        return query;
    }

    /**
     * 配置驱动关键字：配置了什么字段就匹配什么，不再要求实体标 keyword=true；
     * 未配置（空列表）时关键字不生效——显式优先，没有注解候选集回退。
     */
    @Test
    void 配置驱动关键字按声明字段匹配() {
        QueryDefinition<OpenTableEntity> definition = QueryDefinition.open(OpenTableEntity.class);
        QueryWrapper<OpenTableEntity> wrapper = definition.newWrapper();

        // 实体没标 keyword=true，配置驱动照样可用；未标注解的普通字符串列也在可选范围
        assertTrue(definition.applyConfiguredKeyword(wrapper, " 张三 ", List.of("name", "remark")));
        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("name LIKE"), sql);
        assertTrue(sql.contains("remark LIKE"), sql);
        assertTrue(sql.contains("OR"), sql);
        assertTrue(wrapper.getParamNameValuePairs().values().contains("%张三%"));
    }

    @Test
    void 配置驱动关键字未配置时不生效() {
        QueryDefinition<OpenTableEntity> definition = QueryDefinition.open(OpenTableEntity.class);
        QueryWrapper<OpenTableEntity> wrapper = definition.newWrapper();

        // 配置即事实源：没配 keywordFields 就是关键字不生效，不回退注解候选集
        assertFalse(definition.applyConfiguredKeyword(wrapper, "abc", List.of()));
        assertFalse(definition.applyConfiguredKeyword(wrapper, "abc", null));
        assertFalse(definition.applyConfiguredKeyword(wrapper, null, List.of("name")));
        assertEquals("", wrapper.getSqlSegment());
    }

    @Test
    void 配置驱动关键字禁止清单() {
        QueryDefinition<OpenTableEntity> definition = QueryDefinition.open(OpenTableEntity.class);

        // 不存在的字段：列出可选值
        BusinessException unknown = assertThrows(BusinessException.class,
            () -> definition.applyConfiguredKeyword(definition.newWrapper(), "abc", List.of("nope")));
        assertEquals(ResultCode.BAD_REQUEST, unknown.getResultCode());
        assertTrue(unknown.getMessage().contains("不支持的关键字匹配字段：nope"), unknown.getMessage());
        assertTrue(unknown.getMessage().contains("remark"), unknown.getMessage());

        // 不开放列（敏感命名/ignore/逻辑删除/主键）：区分提示
        for (String column : List.of("passwordHash", "internalNote", "deleted", "id")) {
            BusinessException excluded = assertThrows(BusinessException.class,
                () -> definition.applyConfiguredKeyword(definition.newWrapper(), "abc", List.of(column)),
                "列 " + column + " 应被禁止");
            assertEquals(ResultCode.BAD_REQUEST, excluded.getResultCode());
            assertTrue(excluded.getMessage().contains("不开放"), excluded.getMessage());
        }

        // 非字符串列（weekday 等数字/时间列在别的实体；本实体用 tags 不可推断列同样不在规格里）
        QueryDefinition<com.cornerstone.module.organization.domain.entity.TimeSlotEntity> slots =
            QueryDefinition.open(com.cornerstone.module.organization.domain.entity.TimeSlotEntity.class);
        BusinessException notString = assertThrows(BusinessException.class,
            () -> slots.applyConfiguredKeyword(slots.newWrapper(), "abc", List.of("weekday")));
        assertEquals(ResultCode.BAD_REQUEST, notString.getResultCode());
        assertTrue(notString.getMessage().contains("必须是字符串列"), notString.getMessage());

        // 护栏：重复字段拒绝（防配置错误，不是缩小范围）
        BusinessException duplicated = assertThrows(BusinessException.class,
            () -> definition.applyConfiguredKeyword(definition.newWrapper(), "abc", List.of("name", "name")));
        assertEquals(ResultCode.BAD_REQUEST, duplicated.getResultCode());
        assertTrue(duplicated.getMessage().contains("重复"), duplicated.getMessage());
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

    /** keyword 靠 LIKE 实现，没声明 contains 的字段标 keyword=true 属于服务端配置错误 */
    static class KeywordWithoutContainsEntity {

        @TableId
        private Long id;

        @QueryField(keyword = true)
        private String name;
    }

    /** 模拟家长列表：默认序 student_id ASC, is_primary DESC，且自带 id ASC 作最后一级 */
    static class ParentLikeEntity {

        @TableId
        private Long id;

        @QueryField(preset = QueryField.OpsPreset.EXACT)
        private Long studentId;

        @QueryField(preset = QueryField.OpsPreset.EXACT)
        private Boolean isPrimary;

        @QueryField(preset = QueryField.OpsPreset.TEXT)
        private String parentName;
    }

    /** 整表开放的行为夹具：敏感命名、显式忽略、逻辑删除、不可推断类型、注解细化各一列 */
    static class OpenTableEntity {

        @TableId
        private Long id;

        private String name;

        private String passwordHash;

        @QueryField(ignore = true)
        private String internalNote;

        @QueryField(preset = QueryField.OpsPreset.KEYWORD)
        private String remark;

        @QueryField(value = "displayName", sortable = false)
        private String realName;

        @TableLogic
        private Boolean deleted;

        private List<String> tags;
    }

    @Test
    void 加密字段等值查询翻译为确定性密文() {
        QueryDefinition<com.cornerstone.module.organization.domain.entity.CampusEntity> definition =
            QueryDefinition.open(com.cornerstone.module.organization.domain.entity.CampusEntity.class);
        QueryWrapper<com.cornerstone.module.organization.domain.entity.CampusEntity> wrapper =
            definition.newWrapper();
        definition.apply(wrapper, query(
            "[{\"field\":\"phone\",\"op\":\"eq\",\"value\":\"13800138000\"}]"));

        String expected = com.cornerstone.core.common.security.SensitiveCipher.current()
            .encryptDeterministic("13800138000");
        assertTrue(wrapper.getSqlSegment().contains("phone ="), wrapper.getSqlSegment());
        assertTrue(wrapper.getParamNameValuePairs().values().contains(expected));
        assertFalse(wrapper.getParamNameValuePairs().values().contains("13800138000"));
        // 伴生搜索列只供内部翻译，不暴露为可查询/可排序字段
        assertFalse(definition.conditionSpecs().containsKey("phoneSearch"));
        assertFalse(definition.sortableColumns().containsKey("phoneSearch"));
    }

    @Test
    void 加密字段包含查询翻译为令牌JSON_CONTAINS() {
        QueryDefinition<StudentParentEntity> definition =
            QueryDefinition.open(StudentParentEntity.class);
        QueryWrapper<StudentParentEntity> wrapper = definition.newWrapper();
        definition.apply(wrapper, query(
            "[{\"field\":\"alipayPhone\",\"op\":\"contains\",\"value\":\"8000\"}]"));

        String token = com.cornerstone.core.common.security.SensitiveCipher.current()
            .searchToken("8000");
        assertTrue(wrapper.getSqlSegment().contains("JSON_CONTAINS(alipay_phone_search"),
            wrapper.getSqlSegment());
        assertTrue(wrapper.getParamNameValuePairs().values().contains(token));
        assertFalse(wrapper.getParamNameValuePairs().values().contains("8000"));
    }

    @Test
    void 加密字段关键字搜索混用令牌与明文LIKE() {
        QueryDefinition<TeacherEntity> definition = QueryDefinition.open(TeacherEntity.class);
        QueryWrapper<TeacherEntity> wrapper = definition.newWrapper();

        assertTrue(definition.applyKeyword(wrapper, "8000", null));
        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("JSON_CONTAINS(phone_search"), sql);
        assertTrue(sql.contains("teacher_code LIKE"), sql);
        assertTrue(sql.contains("teacher_name LIKE"), sql);
        String token = com.cornerstone.core.common.security.SensitiveCipher.current()
            .searchToken("8000");
        assertTrue(wrapper.getParamNameValuePairs().values().contains(token));
        assertTrue(wrapper.getParamNameValuePairs().values().contains("%8000%"));
        assertFalse(wrapper.getParamNameValuePairs().values().contains("8000"));
    }

    // ---------------------------------------------------------- schema 驱动定义

    /** 模拟 v_class_roster 教学样板的 INFORMATION_SCHEMA 列清单 */
    private static List<QueryDefinition.SchemaColumn> rosterColumns() {
        return List.of(
            new QueryDefinition.SchemaColumn("id", "bigint", "bigint(20)"),
            new QueryDefinition.SchemaColumn("institution_id", "bigint", "bigint(20)"),
            new QueryDefinition.SchemaColumn("student_no", "varchar", "varchar(32)"),
            new QueryDefinition.SchemaColumn("student_name", "varchar", "varchar(64)"),
            new QueryDefinition.SchemaColumn("campus_name", "varchar", "varchar(64)"),
            new QueryDefinition.SchemaColumn("status", "varchar", "varchar(16)"),
            new QueryDefinition.SchemaColumn("channel", "varchar", "varchar(16)"),
            new QueryDefinition.SchemaColumn("joined_at", "date", "date"),
            new QueryDefinition.SchemaColumn("left_at", "date", "date"),
            new QueryDefinition.SchemaColumn("created_at", "datetime", "datetime"),
            new QueryDefinition.SchemaColumn("enabled_flag", "tinyint", "tinyint(1)"),
            new QueryDefinition.SchemaColumn("amount", "decimal", "decimal(10,2)"),
            new QueryDefinition.SchemaColumn("payload", "binary", "binary(16)"),
            new QueryDefinition.SchemaColumn("password_hash", "varchar", "varchar(128)"),
            new QueryDefinition.SchemaColumn("deleted", "tinyint", "tinyint(1)"),
            new QueryDefinition.SchemaColumn("created_by", "bigint", "bigint(20)"));
    }

    @Test
    void schema推导与整表开放同构的查询能力() {
        QueryDefinition<Object> definition = QueryDefinition.fromSchema("v_class_roster", rosterColumns());

        // 机构收窄列：不进客户端白名单，但守卫/ORG_SCOPE 能取到列名
        assertEquals("institution_id", definition.column("institutionId"));
        // 列名转驼峰进白名单；主键/审计/删除/敏感命名固定不开放
        assertTrue(definition.conditionSpecs().containsKey("studentName"));
        assertTrue(definition.conditionSpecs().containsKey("joinedAt"));
        assertTrue(definition.sortableColumns().containsKey("campusName"));
        assertFalse(definition.conditionSpecs().containsKey("id"));
        assertFalse(definition.conditionSpecs().containsKey("deleted"));
        assertFalse(definition.conditionSpecs().containsKey("createdBy"));
        assertFalse(definition.conditionSpecs().containsKey("passwordHash"));
        // 无法映射的类型静默跳过（binary）
        assertFalse(definition.conditionSpecs().containsKey("payload"));

        // 类型映射：varchar→STRING（含 contains）、date→LOCAL_DATE、datetime→LOCAL_DATE_TIME、
        // tinyint(1)→BOOLEAN、decimal→BIG_DECIMAL
        assertEquals(ValueType.STRING, definition.conditionSpecs().get("studentName").valueType());
        assertEquals(ValueType.LOCAL_DATE, definition.conditionSpecs().get("joinedAt").valueType());
        assertEquals(ValueType.LOCAL_DATE_TIME, definition.conditionSpecs().get("createdAt").valueType());
        assertEquals(ValueType.BOOLEAN, definition.conditionSpecs().get("enabledFlag").valueType());
        assertEquals(ValueType.BIG_DECIMAL, definition.conditionSpecs().get("amount").valueType());

        // 条件与排序在 wrapper 上照常工作
        QueryWrapper<Object> wrapper = definition.newWrapper();
        definition.apply(wrapper, query("""
            [
              {"field":"studentName","op":"contains","value":"廖"},
              {"field":"joinedAt","op":"gte","value":"2026-01-01"}
            ]
            """));
        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("student_name LIKE"), sql);
        assertTrue(sql.contains("joined_at >="), sql);

        // 配置默认序（含末位压 id 兜底）在 allColumns 里可解析
        QueryDefinition<Object> sorted = definition.defaultSorts(
            new QueryDefinition.SortKey("joinedAt", false), new QueryDefinition.SortKey("id", false));
        QueryWrapper<Object> sortWrapper = sorted.newWrapper();
        sorted.apply(sortWrapper, query(null));
        assertTrue(sortWrapper.getSqlSegment().contains("joined_at DESC"), sortWrapper.getSqlSegment());

        // 配置驱动的关键字在视图列上照常工作
        QueryWrapper<Object> keywordWrapper = definition.newWrapper();
        assertTrue(definition.applyConfiguredKeyword(
            keywordWrapper, "廖", List.of("studentNo", "studentName")));
        String keywordSql = keywordWrapper.getSqlSegment();
        assertTrue(keywordSql.contains("student_no LIKE"), keywordSql);
        assertTrue(keywordSql.contains("student_name LIKE"), keywordSql);
    }

    @Test
    void schema无创建时间列默认按主键倒序() {
        QueryDefinition<Object> definition = QueryDefinition.fromSchema("v_plain", List.of(
            new QueryDefinition.SchemaColumn("id", "bigint", "bigint(20)"),
            new QueryDefinition.SchemaColumn("name", "varchar", "varchar(64)")));
        QueryWrapper<Object> wrapper = definition.newWrapper();
        definition.apply(wrapper, query(null));
        assertTrue(wrapper.getSqlSegment().contains("id DESC"), wrapper.getSqlSegment());
    }

    @Test
    void schema缺id稳定键列直接400() {
        BusinessException exception = assertThrows(BusinessException.class,
            () -> QueryDefinition.fromSchema("v_no_id", List.of(
                new QueryDefinition.SchemaColumn("student_no", "varchar", "varchar(32)"))));
        assertTrue(exception.getMessage().contains("稳定键列 id"), exception.getMessage());
        assertTrue(exception.getResultCode() == ResultCode.BAD_REQUEST, exception.getMessage());
    }

    @Test
    void schema非法列名与空清单400() {
        BusinessException badColumn = assertThrows(BusinessException.class,
            () -> QueryDefinition.fromSchema("v_bad", List.of(
                new QueryDefinition.SchemaColumn("stu`drop", "varchar", "varchar(32)"))));
        assertTrue(badColumn.getMessage().contains("字母、数字和下划线"), badColumn.getMessage());

        BusinessException empty = assertThrows(BusinessException.class,
            () -> QueryDefinition.fromSchema("v_empty", List.of()));
        assertTrue(empty.getMessage().contains("没有任何字段"), empty.getMessage());
    }

    @Test
    void 下划线转驼峰与标识符校验() {
        assertEquals("institutionId", QueryDefinition.underlineToCamel("institution_id"));
        assertEquals("id", QueryDefinition.underlineToCamel("id"));
        assertEquals("", QueryDefinition.underlineToCamel(""));
        assertTrue(QueryDefinition.isSchemaIdentifier("v_class_roster"));
        assertFalse(QueryDefinition.isSchemaIdentifier("v-1;drop"));
        assertFalse(QueryDefinition.isSchemaIdentifier(null));
    }
}
