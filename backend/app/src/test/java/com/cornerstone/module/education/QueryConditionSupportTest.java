package com.cornerstone.module.education;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.model.QueryConditionSupport;
import com.cornerstone.core.common.model.QueryConditionSupport.FieldSpec;
import com.cornerstone.core.common.model.QueryConditionSupport.ValueType;
import com.cornerstone.module.education.domain.entity.ClassStudentEntity;
import java.util.Map;
import java.util.function.BiConsumer;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 可配置查询条件执行器的白名单、值类型与 SQL 片段生成。
 *
 * <p>这里只验生成的 wrapper 片段与拒绝口径；真正跑 SQL 的分页链路由 Web 切片测试与手测覆盖。</p>
 */
class QueryConditionSupportTest {

    private static final Map<String, FieldSpec<ClassStudentEntity>> SPECS = Map.of(
        "classId", FieldSpec.column(ClassStudentEntity::getClassId, ValueType.LONG, "eq"),
        "status", FieldSpec.column(ClassStudentEntity::getStatus, ValueType.STRING, "eq", "in"),
        "joinedAt", FieldSpec.column(ClassStudentEntity::getJoinedAt, ValueType.LOCAL_DATE, "gte", "lte"),
        "studentName", FieldSpec.custom(ValueType.STRING,
            studentNameCondition(), "contains"));

    /** 无 Spring 上下文时 lambda 列名缓存要手动初始化，否则 getSqlSegment() 直接抛错 */
    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(
            new MapperBuilderAssistant(new MybatisConfiguration(), ""), ClassStudentEntity.class);
    }

    @Test
    void appliesEqContainsAndInWithBoundValues() {
        LambdaQueryWrapper<ClassStudentEntity> wrapper = new LambdaQueryWrapper<>();
        QueryConditionSupport.apply(wrapper, """
            [
              {"field":"classId","op":"eq","value":"20"},
              {"field":"status","op":"in","values":["active","reserved"]},
              {"field":"studentName","op":"contains","value":"张"}
            ]
            """, SPECS);
        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("class_id ="), sql);
        assertTrue(sql.contains("status IN"), sql);
        assertTrue(sql.contains("student_name LIKE"), sql);
    }

    @Test
    void blankConditionsAreNoOp() {
        LambdaQueryWrapper<ClassStudentEntity> wrapper = new LambdaQueryWrapper<>();
        assertDoesNotThrow(() -> QueryConditionSupport.apply(wrapper, "  ", SPECS));
        assertTrue(wrapper.getSqlSegment().isBlank());
    }

    @Test
    void rejectsUnknownField() {
        LambdaQueryWrapper<ClassStudentEntity> wrapper = new LambdaQueryWrapper<>();
        BusinessException exception = assertThrows(BusinessException.class,
            () -> QueryConditionSupport.apply(wrapper,
                "[{\"field\":\"institutionId\",\"op\":\"eq\",\"value\":\"1\"}]", SPECS));
        assertEquals(ResultCode.BAD_REQUEST, exception.getResultCode());
        assertTrue(exception.getMessage().contains("不支持的查询字段"));
    }

    @Test
    void rejectsOperatorNotDeclaredForField() {
        LambdaQueryWrapper<ClassStudentEntity> wrapper = new LambdaQueryWrapper<>();
        BusinessException exception = assertThrows(BusinessException.class,
            () -> QueryConditionSupport.apply(wrapper,
                "[{\"field\":\"studentName\",\"op\":\"in\",\"values\":[\"张\"]}]", SPECS));
        assertTrue(exception.getMessage().contains("不支持查询方式"));
    }

    @Test
    void rejectsNonNumericLongValue() {
        LambdaQueryWrapper<ClassStudentEntity> wrapper = new LambdaQueryWrapper<>();
        BusinessException exception = assertThrows(BusinessException.class,
            () -> QueryConditionSupport.apply(wrapper,
                "[{\"field\":\"classId\",\"op\":\"eq\",\"value\":\"abc\"}]", SPECS));
        assertTrue(exception.getMessage().contains("必须是数字"));
    }

    @Test
    void rejectsMalformedDate() {
        LambdaQueryWrapper<ClassStudentEntity> wrapper = new LambdaQueryWrapper<>();
        BusinessException exception = assertThrows(BusinessException.class,
            () -> QueryConditionSupport.apply(wrapper,
                "[{\"field\":\"joinedAt\",\"op\":\"gte\",\"value\":\"2026/01/01\"}]", SPECS));
        assertTrue(exception.getMessage().contains("必须是日期"));
    }

    @Test
    void rejectsMalformedDateInsideInValues() {
        // in 的日期值必须在校验阶段就拦下：留到绑定阶段会抛未包装的解析异常（500）
        Map<String, FieldSpec<ClassStudentEntity>> specs = Map.of(
            "joinedAt", FieldSpec.column(ClassStudentEntity::getJoinedAt, ValueType.LOCAL_DATE, "in"));
        LambdaQueryWrapper<ClassStudentEntity> wrapper = new LambdaQueryWrapper<>();
        BusinessException exception = assertThrows(BusinessException.class,
            () -> QueryConditionSupport.apply(wrapper,
                "[{\"field\":\"joinedAt\",\"op\":\"in\",\"values\":[\"2026-01-01\",\"2026/01/02\"]}]", specs));
        assertEquals(ResultCode.BAD_REQUEST, exception.getResultCode());
        assertTrue(exception.getMessage().contains("必须是日期"));
    }

    @Test
    void rejectsTooManyConditions() {
        LambdaQueryWrapper<ClassStudentEntity> wrapper = new LambdaQueryWrapper<>();
        StringBuilder json = new StringBuilder("[");
        for (int i = 0; i < 11; i++) {
            if (i > 0) {
                json.append(',');
            }
            json.append("{\"field\":\"classId\",\"op\":\"eq\",\"value\":\"20\"}");
        }
        json.append(']');
        BusinessException exception = assertThrows(BusinessException.class,
            () -> QueryConditionSupport.apply(wrapper, json.toString(), SPECS));
        assertTrue(exception.getMessage().contains("最多"));
    }

    @Test
    void rejectsNonArrayJson() {
        LambdaQueryWrapper<ClassStudentEntity> wrapper = new LambdaQueryWrapper<>();
        BusinessException exception = assertThrows(BusinessException.class,
            () -> QueryConditionSupport.apply(wrapper, "{\"field\":\"classId\"}", SPECS));
        assertTrue(exception.getMessage().contains("JSON 数组"));
    }

    @Test
    void escapeLikeNeutralizesWildcards() {
        assertEquals("a\\%b\\_c\\\\d", QueryConditionSupport.escapeLike("a%b_c\\d"));
    }

    @Test
    void appliesIsNullAndIsNotNullWithoutValue() {
        Map<String, FieldSpec<ClassStudentEntity>> specs = Map.of(
            "classId", FieldSpec.column(ClassStudentEntity::getClassId, ValueType.LONG,
                "isnull", "isnotnull"));
        LambdaQueryWrapper<ClassStudentEntity> nullWrapper = new LambdaQueryWrapper<>();
        QueryConditionSupport.apply(nullWrapper,
            "[{\"field\":\"classId\",\"op\":\"isNull\",\"value\":\"0\"}]", specs);
        assertTrue(nullWrapper.getSqlSegment().contains("class_id IS NULL"),
            nullWrapper.getSqlSegment());

        LambdaQueryWrapper<ClassStudentEntity> notNullWrapper = new LambdaQueryWrapper<>();
        QueryConditionSupport.apply(notNullWrapper,
            "[{\"field\":\"classId\",\"op\":\"isNotNull\"}]", specs);
        assertTrue(notNullWrapper.getSqlSegment().contains("class_id IS NOT NULL"),
            notNullWrapper.getSqlSegment());
    }

    @Test
    void bindsLocalTimeValuesAndRejectsMalformedTime() {
        Map<String, FieldSpec<Object>> specs = Map.of(
            "startTime", FieldSpec.column("start_time", ValueType.LOCAL_TIME, "gte", "lte"));
        com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Object> wrapper =
            new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
        QueryConditionSupport.apply(wrapper,
            "[{\"field\":\"startTime\",\"op\":\"gte\",\"value\":\"08:00:00\"}]", specs);
        assertTrue(wrapper.getSqlSegment().contains("start_time >="), wrapper.getSqlSegment());
        assertTrue(wrapper.getParamNameValuePairs().values()
            .contains(java.time.LocalTime.of(8, 0)));

        com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Object> badWrapper =
            new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
        BusinessException exception = assertThrows(BusinessException.class,
            () -> QueryConditionSupport.apply(badWrapper,
                "[{\"field\":\"startTime\",\"op\":\"gte\",\"value\":\"25:99\"}]", specs));
        assertEquals(ResultCode.BAD_REQUEST, exception.getResultCode());
        assertTrue(exception.getMessage().contains("必须是时间"), exception.getMessage());
    }

    private static BiConsumer<LambdaQueryWrapper<ClassStudentEntity>,
        QueryConditionSupport.Condition> studentNameCondition() {
        return (wrapper, condition) -> wrapper.apply(
            "student_id IN (SELECT id FROM jp_student WHERE deleted = 0 AND student_name LIKE {0})",
            "%" + QueryConditionSupport.escapeLike(condition.value()) + "%");
    }
}
