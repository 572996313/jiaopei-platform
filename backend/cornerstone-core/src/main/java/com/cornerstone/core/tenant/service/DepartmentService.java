package com.cornerstone.core.tenant.service;

import com.cornerstone.core.tenant.domain.DepartmentEntity;
import com.cornerstone.core.tenant.dto.DepartmentCreateRequest;
import com.cornerstone.core.tenant.dto.DepartmentLeaderOptionView;
import com.cornerstone.core.tenant.dto.DepartmentTreeNodeView;
import com.cornerstone.core.tenant.dto.DepartmentUpdateRequest;
import java.util.List;

public interface DepartmentService {

    /**
     * 部门树。{@code institutionId} 为空取当前登录机构；平台管理员可指定任意机构，
     * 其他账号只能查自己所属机构。
     */
    List<DepartmentTreeNodeView> listDepartmentTree(Long institutionId);

    /**
     * 部门负责人下拉选项（已挂在负责人位的账号，displayName 优先退回 username）。
     * 未指定机构时：平台管理员返回全机构映射清单（选项要覆盖管理员可见的所有行），
     * 其他账号回退登录机构；指定机构时按 {@link #listDepartmentTree(Long)} 同口径校验，
     * 平台管理员可指定任意机构。供通用列表的 department-leaders 数据源把
     * leaderUserId 映射成展示名。
     */
    List<DepartmentLeaderOptionView> listLeaderOptions(Long institutionId);

    DepartmentEntity createDepartment(DepartmentCreateRequest request);

    DepartmentEntity updateDepartment(Long departmentId, DepartmentUpdateRequest request);

    /** 删除前要求没有下级部门、没有用户挂在这个部门下。 */
    void deleteDepartment(Long departmentId);
}
