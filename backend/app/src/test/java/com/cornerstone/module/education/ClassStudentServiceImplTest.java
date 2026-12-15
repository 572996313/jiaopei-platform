package com.cornerstone.module.education;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.module.education.domain.entity.ClassStudentEntity;
import com.cornerstone.module.education.mapper.ClassStudentMapper;
import com.cornerstone.module.education.mapper.ClassTypeMapper;
import com.cornerstone.module.education.mapper.CourseMapper;
import com.cornerstone.module.education.mapper.StudentMapper;
import com.cornerstone.module.education.mapper.TeachingClassMapper;
import com.cornerstone.module.education.support.DictValueValidator;
import com.cornerstone.module.education.teachingclass.dto.ClassStudentPageQuery;
import com.cornerstone.module.education.teachingclass.service.impl.ClassStudentServiceImpl;
import java.util.List;
import java.util.Set;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * 名册分页的条件装配顺序：强制范围在前、客户端 conditions 在后。
 *
 * <p>这里锁住两件事：受限角色的校区收窄不会被 conditions 顶掉；
 * 学员姓名子查询带机构过滤且值走绑定参数（不拼进 SQL）。</p>
 */
class ClassStudentServiceImplTest {

    private static final long INSTITUTION_ID = 1L;
    private static final long CAMPUS_ID = 20L;
    private static final long CLASS_ID = 30L;

    private final ClassStudentMapper classStudentMapper = mock(ClassStudentMapper.class);
    private final TeachingClassMapper teachingClassMapper = mock(TeachingClassMapper.class);
    private final StudentMapper studentMapper = mock(StudentMapper.class);
    /** 视图回带课程/班型名称用，本测试只关心条件装配，保持空实现即可 */
    private final CourseMapper courseMapper = mock(CourseMapper.class);
    private final ClassTypeMapper classTypeMapper = mock(ClassTypeMapper.class);
    private final DictValueValidator dictValueValidator = mock(DictValueValidator.class);

    private ClassStudentServiceImpl service;

    /** 无 Spring 上下文时 lambda 列名缓存要手动初始化，否则 getSqlSegment() 直接抛错 */
    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(
            new MapperBuilderAssistant(new MybatisConfiguration(), ""), ClassStudentEntity.class);
    }

    @BeforeEach
    void setUp() {
        service = new ClassStudentServiceImpl(classStudentMapper, teachingClassMapper,
            studentMapper, courseMapper, classTypeMapper, dictValueValidator);
        when(classStudentMapper.selectPage(any(), any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void campusScopeStillAppliesWhenConditionsAskForAnotherClass() {
        authenticate(Set.of(CAMPUS_ID));

        service.pageClassStudents(queryWithConditions(
            "[{\"field\":\"classId\",\"op\":\"eq\",\"value\":\"999\"}]"));

        String sql = capturedSql();
        // 先按可见班级收窄（子查询），再追加客户端 classId：后者只能是 AND，不能放宽范围
        assertTrue(sql.contains("class_id IN (SELECT id FROM jp_class"), sql);
        assertTrue(sql.contains("class_id ="), sql);
    }

    @Test
    void emptyWhitelistFailsClosedEvenWithConditions() {
        authenticate(Set.of());

        service.pageClassStudents(queryWithConditions(
            "[{\"field\":\"classId\",\"op\":\"eq\",\"value\":\"999\"}]"));

        String sql = capturedSql();
        assertTrue(sql.replace(" ", "").contains("1=0"), sql);
    }

    @Test
    void studentNameConditionUsesParameterizedSubqueryWithInstitution() {
        authenticate(Set.of(CAMPUS_ID));

        service.pageClassStudents(queryWithConditions(
            "[{\"field\":\"studentName\",\"op\":\"contains\",\"value\":\"张\"}]"));

        LambdaQueryWrapper<ClassStudentEntity> wrapper = capturedWrapper();
        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("student_id IN (SELECT id FROM jp_student"), sql);
        assertTrue(sql.contains("institution_id ="), sql);
        // 姓名不拼进 SQL，而是绑定参数
        assertFalse(sql.contains("张"), sql);
        assertTrue(wrapper.getParamNameValuePairs().containsValue("%张%"),
            wrapper.getParamNameValuePairs().toString());
    }

    @Test
    void unknownFieldRejectedBeforeTouchingDatabase() {
        authenticate(Set.of(CAMPUS_ID));

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service.pageClassStudents(queryWithConditions(
                "[{\"field\":\"institutionId\",\"op\":\"eq\",\"value\":\"1\"}]")));
        assertEquals(ResultCode.BAD_REQUEST, exception.getResultCode());
        assertTrue(exception.getMessage().contains("不支持的查询字段"));
    }

    @Test
    void conditionOperatorNotDeclaredForFieldRejected() {
        authenticate(Set.of(CAMPUS_ID));

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service.pageClassStudents(queryWithConditions(
                "[{\"field\":\"studentName\",\"op\":\"in\",\"values\":[\"张\"]}]")));
        assertTrue(exception.getMessage().contains("不支持查询方式"));
    }

    private ClassStudentPageQuery queryWithConditions(String conditions) {
        ClassStudentPageQuery query = new ClassStudentPageQuery();
        query.setPage(1);
        query.setPageSize(20);
        query.setConditions(conditions);
        return query;
    }

    @SuppressWarnings("unchecked")
    private LambdaQueryWrapper<ClassStudentEntity> capturedWrapper() {
        ArgumentCaptor<LambdaQueryWrapper<ClassStudentEntity>> captor =
            ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        org.mockito.Mockito.verify(classStudentMapper).selectPage(any(), captor.capture());
        return captor.getValue();
    }

    private String capturedSql() {
        return capturedWrapper().getSqlSegment();
    }

    private void authenticate(Set<Long> campusIds) {
        AuthenticatedUser user = new AuthenticatedUser(1L, INSTITUTION_ID, "operator",
            Set.of("INSTITUTION_ADMIN"), Set.of(), Boolean.FALSE, "admin", "CAMPUS", campusIds);
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(user, "token", List.of()));
    }
}
