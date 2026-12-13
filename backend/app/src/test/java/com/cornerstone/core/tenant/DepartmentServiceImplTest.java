package com.cornerstone.core.tenant;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.tenant.domain.DepartmentEntity;
import com.cornerstone.core.tenant.dto.DepartmentCreateRequest;
import com.cornerstone.core.tenant.dto.DepartmentTreeNodeView;
import com.cornerstone.core.tenant.dto.DepartmentUpdateRequest;
import com.cornerstone.core.tenant.mapper.DepartmentMapper;
import com.cornerstone.core.tenant.mapper.InstitutionMapper;
import com.cornerstone.core.tenant.service.impl.DepartmentServiceImpl;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DepartmentServiceImplTest {

    private final DepartmentMapper departmentMapper = mock(DepartmentMapper.class);
    private final InstitutionMapper institutionMapper = mock(InstitutionMapper.class);
    private final DepartmentServiceImpl service =
        new DepartmentServiceImpl(departmentMapper, institutionMapper);

    @BeforeAll
    static void initMybatisTableInfo() {
        // 纯 Mockito 单测没有 MyBatis 容器，需手动初始化实体表信息，
        // 否则捕获的 LambdaQueryWrapper 在 getSqlSegment() 时找不到 lambda 缓存。
        TableInfoHelper.initTableInfo(
            new MapperBuilderAssistant(new MybatisConfiguration(), ""), DepartmentEntity.class);
    }

    @Test
    void createDepartmentComputesPathAndLevelFromParent() {
        DepartmentEntity parent = department(10L, 1L, null, "/10/", 1, 0);
        when(departmentMapper.selectById(10L)).thenReturn(parent);
        when(departmentMapper.selectCount(any(LambdaQueryWrapper.class))).thenReturn(0L);
        doAnswer(invocation -> {
            DepartmentEntity inserting = invocation.getArgument(0);
            inserting.setId(99L);
            return 1;
        }).when(departmentMapper).insert(any(DepartmentEntity.class));

        DepartmentEntity created = service.createDepartment(new DepartmentCreateRequest(
            1L, 10L, "JWB", "教务部", null, 5, "active", null));

        assertEquals(10L, created.getParentId());
        assertEquals(2, created.getDeptLevel());
        assertEquals("/10/99/", created.getDeptPath());
        assertEquals("JWB", created.getDeptCode());
        verify(departmentMapper).updateById(created);
    }

    @Test
    void updateDepartmentRejectsMovingUnderOwnDescendant() {
        DepartmentEntity node = department(10L, 1L, null, "/10/", 1, 0);
        DepartmentEntity child = department(11L, 1L, 10L, "/10/11/", 2, 0);
        when(departmentMapper.selectById(10L)).thenReturn(node);
        when(departmentMapper.selectById(11L)).thenReturn(child);

        assertThrows(BusinessException.class, () -> service.updateDepartment(10L,
            new DepartmentUpdateRequest(null, "教务部", 11L, null, 0, "active", null)));
    }

    @Test
    void updateDepartmentRewritesDescendantPathsWhenMoved() {
        DepartmentEntity node = department(10L, 1L, null, "/10/", 1, 0);
        DepartmentEntity newParent = department(20L, 1L, null, "/20/", 1, 0);
        when(departmentMapper.selectById(10L)).thenReturn(node);
        when(departmentMapper.selectById(20L)).thenReturn(newParent);

        service.updateDepartment(10L,
            new DepartmentUpdateRequest(null, "教务部", 20L, null, 0, "active", null));

        assertEquals(20L, node.getParentId());
        assertEquals(2, node.getDeptLevel());
        assertEquals("/20/10/", node.getDeptPath());
        verify(departmentMapper).moveDescendants(eq(1L), eq(10L), eq("/10/"), eq("/20/10/"), eq(1));
    }

    @Test
    void updateDepartmentDoesNotTouchDescendantsWhenParentUnchanged() {
        DepartmentEntity node = department(10L, 1L, 20L, "/20/10/", 2, 0);
        DepartmentEntity parent = department(20L, 1L, null, "/20/", 1, 0);
        when(departmentMapper.selectById(10L)).thenReturn(node);
        when(departmentMapper.selectById(20L)).thenReturn(parent);

        service.updateDepartment(10L,
            new DepartmentUpdateRequest(null, "教务部改名", 20L, null, 0, "active", null));

        verify(departmentMapper, never()).moveDescendants(anyLong(), anyLong(), anyString(),
            anyString(), anyInt());
    }

    @Test
    void deleteDepartmentRejectsWhenChildrenExist() {
        DepartmentEntity node = department(10L, 1L, null, "/10/", 1, 0);
        when(departmentMapper.selectById(10L)).thenReturn(node);
        when(departmentMapper.selectCount(any(LambdaQueryWrapper.class))).thenReturn(1L);

        assertThrows(BusinessException.class, () -> service.deleteDepartment(10L));
        verify(departmentMapper, never()).physicalDeleteById(anyLong());
    }

    @Test
    void deleteDepartmentRejectsWhenUsersStillBelong() {
        DepartmentEntity node = department(10L, 1L, null, "/10/", 1, 0);
        when(departmentMapper.selectById(10L)).thenReturn(node);
        when(departmentMapper.selectCount(any(LambdaQueryWrapper.class))).thenReturn(0L);
        when(departmentMapper.countUsersByDepartment(10L)).thenReturn(2L);

        assertThrows(BusinessException.class, () -> service.deleteDepartment(10L));
        verify(departmentMapper, never()).physicalDeleteById(anyLong());
    }

    @Test
    void deleteDepartmentRemovesLeafWithoutUsersPhysically() {
        DepartmentEntity node = department(10L, 1L, null, "/10/", 1, 0);
        when(departmentMapper.selectById(10L)).thenReturn(node);
        when(departmentMapper.selectCount(any(LambdaQueryWrapper.class))).thenReturn(0L);
        when(departmentMapper.countUsersByDepartment(10L)).thenReturn(0L);
        when(departmentMapper.physicalDeleteById(10L)).thenReturn(1);

        service.deleteDepartment(10L);

        verify(departmentMapper).physicalDeleteById(10L);
        // 唯一键含 deleted，墓碑会让同编码建不回来，也会挡住父组织删除，所以必须物理删
        verify(departmentMapper, never()).deleteById(anyLong());
    }

    @Test
    void updateDepartmentMovesEmptyLeafToAnotherInstitution() {
        DepartmentEntity node = department(10L, 1L, null, "/10/", 1, 0);
        when(departmentMapper.selectById(10L)).thenReturn(node);
        when(departmentMapper.selectCount(any(LambdaQueryWrapper.class))).thenReturn(0L);
        when(departmentMapper.countUsersByDepartment(10L)).thenReturn(0L);

        service.updateDepartment(10L,
            new DepartmentUpdateRequest(2L, "教务部", null, null, 0, "active", null));

        assertEquals(2L, node.getInstitutionId());
        assertEquals("/10/", node.getDeptPath());
        assertEquals(1, node.getDeptLevel());
        verify(departmentMapper).updateById(node);
    }

    @Test
    void updateDepartmentRejectsInstitutionMoveWhenChildrenExist() {
        DepartmentEntity node = department(10L, 1L, null, "/10/", 1, 0);
        when(departmentMapper.selectById(10L)).thenReturn(node);
        when(departmentMapper.selectCount(any(LambdaQueryWrapper.class))).thenReturn(1L);

        assertThrows(BusinessException.class, () -> service.updateDepartment(10L,
            new DepartmentUpdateRequest(2L, "教务部", null, null, 0, "active", null)));
        verify(departmentMapper, never()).updateById(any(DepartmentEntity.class));
    }

    @Test
    void updateDepartmentRejectsInstitutionMoveWhenUsersExist() {
        DepartmentEntity node = department(10L, 1L, null, "/10/", 1, 0);
        when(departmentMapper.selectById(10L)).thenReturn(node);
        when(departmentMapper.selectCount(any(LambdaQueryWrapper.class))).thenReturn(0L);
        when(departmentMapper.countUsersByDepartment(10L)).thenReturn(1L);

        assertThrows(BusinessException.class, () -> service.updateDepartment(10L,
            new DepartmentUpdateRequest(2L, "教务部", null, null, 0, "active", null)));
        verify(departmentMapper, never()).updateById(any(DepartmentEntity.class));
    }

    @Test
    void listDepartmentTreeFillsLeaderNameFromDisplayNameThenUsername() {
        DepartmentEntity withLeader = department(10L, 1L, null, "/10/", 1, 0);
        withLeader.setLeaderUserId(100L);
        DepartmentEntity usernameOnly = department(11L, 1L, null, "/11/", 1, 1);
        usernameOnly.setLeaderUserId(101L);
        DepartmentEntity deletedLeader = department(12L, 1L, null, "/12/", 1, 2);
        deletedLeader.setLeaderUserId(102L);
        DepartmentEntity noLeader = department(13L, 1L, null, "/13/", 1, 3);
        when(departmentMapper.selectList(any(LambdaQueryWrapper.class)))
            .thenReturn(List.of(withLeader, usernameOnly, deletedLeader, noLeader));

        Map<String, Object> displayNameRow = new HashMap<>();
        displayNameRow.put("userId", 100L);
        displayNameRow.put("displayName", "张老师");
        Map<String, Object> usernameRow = new HashMap<>();
        usernameRow.put("userId", 101L);
        usernameRow.put("displayName", "teacher101");
        when(departmentMapper.selectLeaderNames(1L))
            .thenReturn(List.of(displayNameRow, usernameRow));

        List<DepartmentTreeNodeView> tree = service.listDepartmentTree(1L);

        Map<Long, String> nameById = new HashMap<>();
        for (DepartmentTreeNodeView node : tree) {
            nameById.put(node.id(), node.leaderName());
        }
        assertEquals("张老师", nameById.get(10L));
        assertEquals("teacher101", nameById.get(11L));
        // 账号已删除（查询结果里没有）时保留旧页面口径，不把雪花 id 直接摊给使用者
        assertEquals("用户 #102", nameById.get(12L));
        assertNull(nameById.get(13L));
    }

    private static DepartmentEntity department(Long id, Long institutionId, Long parentId,
                                               String path, int level, int sortNo) {
        DepartmentEntity entity = new DepartmentEntity();
        entity.setId(id);
        entity.setInstitutionId(institutionId);
        entity.setParentId(parentId);
        entity.setDeptPath(path);
        entity.setDeptLevel(level);
        entity.setSortNo(sortNo);
        entity.setDeptCode("DEPT" + id);
        entity.setDeptName("部门" + id);
        entity.setStatus("active");
        return entity;
    }
}
