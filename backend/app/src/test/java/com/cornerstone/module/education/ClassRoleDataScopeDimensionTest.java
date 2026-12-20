package com.cornerstone.module.education;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.auth.scope.DataScopeLevel;
import com.cornerstone.core.auth.scope.RoleDataScopeOption;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.module.education.domain.entity.TeachingClassEntity;
import com.cornerstone.module.education.mapper.TeachingClassMapper;
import com.cornerstone.module.education.support.ClassRoleDataScopeDimension;
import com.cornerstone.module.organization.domain.entity.CampusEntity;
import com.cornerstone.module.organization.mapper.CampusMapper;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ClassRoleDataScopeDimensionTest {

    private final TeachingClassMapper classMapper = mock(TeachingClassMapper.class);
    private final CampusMapper campusMapper = mock(CampusMapper.class);
    private final ClassRoleDataScopeDimension dimension =
        new ClassRoleDataScopeDimension(classMapper, campusMapper);

    @Test
    void exposesAllRelatedAndCustomLevels() {
        assertEquals("CLASS", dimension.dimensionKey());
        assertEquals(40, dimension.order());
        assertEquals(3, dimension.levels().size());
        assertEquals(DataScopeLevel.ALL, dimension.levels().get(0).code());
        assertFalse(dimension.levels().get(0).requiresValues());
        assertEquals(DataScopeLevel.RELATED, dimension.levels().get(1).code());
        assertFalse(dimension.levels().get(1).requiresValues());
        assertTrue(dimension.levels().get(1).hint() != null && !dimension.levels().get(1).hint().isBlank());
        assertEquals(DataScopeLevel.CUSTOM, dimension.levels().get(2).code());
        assertTrue(dimension.levels().get(2).requiresValues());
    }

    @Test
    void optionsGroupClassesUnderCampusAndMarkDisabledClassesUnselectable() {
        CampusEntity campus = new CampusEntity();
        campus.setId(11L);
        campus.setCampusCode("C01");
        campus.setCampusName("东校区");
        campus.setStatus("active");
        when(campusMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(campus));
        TeachingClassEntity open = new TeachingClassEntity();
        open.setId(101L);
        open.setCampusId(11L);
        open.setClassCode("K01");
        open.setClassName("一班");
        open.setStatus("active");
        TeachingClassEntity disabled = new TeachingClassEntity();
        disabled.setId(102L);
        disabled.setCampusId(11L);
        disabled.setClassCode("K02");
        disabled.setClassName("二班");
        // 班级状态归一后不再有"已结课"，停用的班承担"不可新选"的置灰语义
        disabled.setStatus("disabled");
        when(classMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(open, disabled));

        List<RoleDataScopeOption> options = dimension.options(7L);

        assertEquals(3, options.size());
        RoleDataScopeOption campusNode = options.get(0);
        assertEquals(11L, campusNode.value());
        assertFalse(campusNode.selectable());
        assertNull(campusNode.parentValue());
        RoleDataScopeOption openNode = options.get(1);
        assertEquals(101L, openNode.value());
        assertEquals(11L, openNode.parentValue());
        assertTrue(openNode.selectable());
        RoleDataScopeOption disabledNode = options.get(2);
        assertEquals(102L, disabledNode.value());
        assertFalse(disabledNode.selectable());
    }

    @Test
    void optionsOmitCampusesWithoutClasses() {
        CampusEntity emptyCampus = new CampusEntity();
        emptyCampus.setId(12L);
        emptyCampus.setCampusCode("C02");
        emptyCampus.setCampusName("西校区");
        when(campusMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(emptyCampus));
        when(classMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of());

        assertTrue(dimension.options(7L).isEmpty());
    }

    @Test
    void validateRejectsClassesOutsideInstitution() {
        when(classMapper.selectCount(any(LambdaQueryWrapper.class))).thenReturn(1L);

        assertThrows(BusinessException.class, () -> dimension.validate(7L, List.of(101L, 102L)));
    }

    @Test
    void validateAcceptsOwnedClasses() {
        when(classMapper.selectCount(any(LambdaQueryWrapper.class))).thenReturn(2L);

        dimension.validate(7L, List.of(101L, 102L));
    }
}
