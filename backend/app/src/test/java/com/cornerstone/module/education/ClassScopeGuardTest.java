package com.cornerstone.module.education;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.auth.scope.DataScopeAssignment;
import com.cornerstone.core.auth.scope.DataScopeLevel;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.module.education.domain.entity.ClassStudentEntity;
import com.cornerstone.module.education.domain.entity.StudentEntity;
import com.cornerstone.module.education.mapper.ClassStudentMapper;
import com.cornerstone.module.education.mapper.TeachingClassMapper;
import com.cornerstone.module.education.support.ClassScopeGuard;
import com.cornerstone.module.education.support.EducationCampusScopeSupport;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ClassScopeGuardTest {

    /** 单独跑本测试时没有 Spring 上下文，lambda 列名缓存要手动初始化，否则 getSqlSegment() 直接抛错 */
    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
            ClassStudentEntity.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
            StudentEntity.class);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void customWhitelistNarrowsQueries() {
        authenticate(Map.of("CLASS", new DataScopeAssignment(DataScopeLevel.CUSTOM, Set.of(101L, 102L))));

        assertTrue(ClassScopeGuard.restricted());
        assertEquals(Set.of(101L, 102L), ClassScopeGuard.classIds());
        assertTrue(ClassScopeGuard.canAccess(101L));
        assertFalse(ClassScopeGuard.canAccess(999L));

        LambdaQueryWrapper<ClassStudentEntity> wrapper = new LambdaQueryWrapper<>();
        ClassScopeGuard.apply(wrapper, ClassStudentEntity::getClassId);
        assertTrue(wrapper.getSqlSegment().contains("IN"), wrapper.getSqlSegment());

        QueryWrapper<ClassStudentEntity> stringWrapper = new QueryWrapper<>();
        ClassScopeGuard.apply(stringWrapper, "class_id");
        assertTrue(stringWrapper.getSqlSegment().contains("class_id IN"), stringWrapper.getSqlSegment());
    }

    @Test
    void emptyWhitelistFailsClosed() {
        authenticate(Map.of("CLASS", new DataScopeAssignment(DataScopeLevel.CUSTOM, Set.of())));

        assertTrue(ClassScopeGuard.restricted());
        assertFalse(ClassScopeGuard.canAccess(101L));

        LambdaQueryWrapper<ClassStudentEntity> wrapper = new LambdaQueryWrapper<>();
        ClassScopeGuard.apply(wrapper, ClassStudentEntity::getClassId);
        assertTrue(wrapper.getSqlSegment().replace(" ", "").contains("1=0"), wrapper.getSqlSegment());

        assertThrows(BusinessException.class, () -> ClassScopeGuard.assertClass(101L, "班级"));
        assertThrows(BusinessException.class, () -> ClassScopeGuard.assertUnrestricted("新建班级"));
    }

    @Test
    void allLevelOrMissingDimensionMeansUnrestricted() {
        authenticate(Map.of("CLASS", new DataScopeAssignment(DataScopeLevel.ALL, Set.of())));
        assertFalse(ClassScopeGuard.restricted());
        assertNull(ClassScopeGuard.classIds());

        authenticate(Map.of());
        assertFalse(ClassScopeGuard.restricted());
        assertTrue(ClassScopeGuard.canAccess(999L));
    }

    @Test
    void classWhitelistIsUnionedWithCampusDimension() {
        // 同时配置校区白名单与班级白名单时，两个条件都要落在同一 wrapper 上（取交集而非并集）
        AuthenticatedUser user = new AuthenticatedUser(1L, 9L, "operator", Set.of(), Set.of(),
            Boolean.FALSE, "admin", "CAMPUS", Set.of(11L), null,
            Map.of("CLASS", new DataScopeAssignment(DataScopeLevel.CUSTOM, Set.of(101L))));
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(user, null, List.of()));

        LambdaQueryWrapper<StudentEntity> wrapper = new LambdaQueryWrapper<>();
        EducationCampusScopeSupport.applyStudentVisible(wrapper);

        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("jp_class_student"), sql);
        assertTrue(sql.contains("c.campus_id IN"), sql);
        assertTrue(sql.contains("c.id IN"), sql);
    }

    @Test
    void studentVisibilityDeniesAllWhenWhitelistEmpty() {
        AuthenticatedUser user = new AuthenticatedUser(1L, 9L, "operator", Set.of(), Set.of(),
            Boolean.FALSE, "admin", null, null, null,
            Map.of("CLASS", new DataScopeAssignment(DataScopeLevel.CUSTOM, Set.of())));
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(user, null, List.of()));

        LambdaQueryWrapper<StudentEntity> wrapper = new LambdaQueryWrapper<>();
        EducationCampusScopeSupport.applyStudentVisible(wrapper);
        assertTrue(wrapper.getSqlSegment().replace(" ", "").contains("1=0"), wrapper.getSqlSegment());
    }

    @Test
    void studentWritableRequiresAllMembershipsInWhitelist() {
        authenticate(Map.of("CLASS", new DataScopeAssignment(DataScopeLevel.CUSTOM, Set.of(101L))));
        ClassStudentMapper classStudentMapper = mock(ClassStudentMapper.class);
        TeachingClassMapper teachingClassMapper = mock(TeachingClassMapper.class);
        ClassStudentEntity membership = new ClassStudentEntity();
        membership.setStudentId(7L);
        membership.setClassId(202L);
        when(classStudentMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(membership));

        assertThrows(BusinessException.class, () -> EducationCampusScopeSupport.assertStudentWritable(
            classStudentMapper, teachingClassMapper, 7L));
    }

    @Test
    void sentinelClassColumnKeepsCommonRowsVisibleButNotWritable() {
        authenticate(Map.of("CLASS", new DataScopeAssignment(DataScopeLevel.CUSTOM, Set.of(101L))));

        LambdaQueryWrapper<ClassStudentEntity> wrapper = new LambdaQueryWrapper<>();
        ClassScopeGuard.applyWithAllSentinel(wrapper, ClassStudentEntity::getClassId, 0L);
        assertTrue(wrapper.getSqlSegment().contains("class_id ="), wrapper.getSqlSegment());

        assertThrows(BusinessException.class, () -> ClassScopeGuard.assertClassOrAll(0L, "收费价目", 0L));
        assertThrows(BusinessException.class, () -> ClassScopeGuard.assertClassOrAll(202L, "收费价目", 0L));
        ClassScopeGuard.assertClassOrAll(101L, "收费价目", 0L);
    }

    @Test
    void noAuthenticationMeansUnrestrictedForUnitTests() {
        assertFalse(ClassScopeGuard.restricted());
        assertNull(ClassScopeGuard.classIds());
        ClassScopeGuard.assertClass(123L, "班级");
        ClassScopeGuard.assertClassOrAll(0L, "收费价目", 0L);
    }

    @Test
    void studentIdsSubqueryUsesSessionWhitelist() {
        authenticate(Map.of("CLASS", new DataScopeAssignment(DataScopeLevel.CUSTOM, Set.of(101L))));

        LambdaQueryWrapper<ClassStudentEntity> wrapper = new LambdaQueryWrapper<>();
        ClassScopeGuard.applyStudentIds(wrapper, ClassStudentEntity::getStudentId);
        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("SELECT student_id FROM jp_class_student"), sql);
        assertTrue(sql.contains("class_id IN"), sql);
    }

    private void authenticate(Map<String, DataScopeAssignment> dataScopes) {
        AuthenticatedUser user = new AuthenticatedUser(1L, 9L, "operator", Set.of(), Set.of(),
            Boolean.FALSE, "admin", null, null, null, dataScopes);
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }
}
