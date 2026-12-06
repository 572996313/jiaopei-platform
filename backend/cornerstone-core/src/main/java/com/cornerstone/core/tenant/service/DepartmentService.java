package com.cornerstone.core.tenant.service;

import com.cornerstone.core.tenant.domain.DepartmentEntity;
import com.cornerstone.core.tenant.dto.DepartmentCreateRequest;
import com.cornerstone.core.tenant.dto.DepartmentTreeNodeView;
import com.cornerstone.core.tenant.dto.DepartmentUpdateRequest;
import java.util.List;

public interface DepartmentService {

    /**
     * 部门树。{@code institutionId} 为空取当前登录机构；平台管理员可指定任意机构，
     * 其他账号只能查自己所属机构。
     */
    List<DepartmentTreeNodeView> listDepartmentTree(Long institutionId);

    DepartmentEntity createDepartment(DepartmentCreateRequest request);

    DepartmentEntity updateDepartment(Long departmentId, DepartmentUpdateRequest request);

    /** 删除前要求没有下级部门、没有用户挂在这个部门下。 */
    void deleteDepartment(Long departmentId);
}
