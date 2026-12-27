package com.cornerstone.core.tenant.controller;

import com.cornerstone.core.system.feature.FeatureApi;
import com.cornerstone.core.common.api.ApiResponse;
import com.cornerstone.core.tenant.domain.DepartmentEntity;
import com.cornerstone.core.tenant.dto.DepartmentCreateRequest;
import com.cornerstone.core.tenant.dto.DepartmentLeaderOptionView;
import com.cornerstone.core.tenant.dto.DepartmentTreeNodeView;
import com.cornerstone.core.tenant.dto.DepartmentUpdateRequest;
import com.cornerstone.core.tenant.service.DepartmentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/organizations/departments")
@Tag(name = "部门管理")
public class DepartmentController {

    private final DepartmentService departmentService;

    public DepartmentController(DepartmentService departmentService) {
        this.departmentService = departmentService;
    }

    @Operation(summary = "获取部门树", description = "institutionId 为空取当前登录机构；平台管理员可指定任意机构")
    @GetMapping("/tree")
    @FeatureApi({"system_department", "system_organization"})
    public ApiResponse<List<DepartmentTreeNodeView>> tree(
        @RequestParam(required = false) Long institutionId) {
        return ApiResponse.success("部门树已加载", departmentService.listDepartmentTree(institutionId));
    }

    @Operation(summary = "部门负责人下拉选项",
        description = "已挂在负责人位的账号（displayName 优先退回 username）。"
            + "institutionId 为空取当前登录机构，平台管理员返回全机构选项；"
            + "平台管理员也可指定任意机构。"
            + "供数据源 department-leaders 把部门列表的 leaderUserId 映射成展示名")
    @GetMapping("/leaders")
    @FeatureApi({"system_department", "system_organization"})
    public ApiResponse<List<DepartmentLeaderOptionView>> leaders(
        @RequestParam(required = false) Long institutionId) {
        return ApiResponse.success("负责人选项已加载", departmentService.listLeaderOptions(institutionId));
    }

    @Operation(summary = "新建部门")
    @PostMapping
    @FeatureApi({"system_department_manage", "system_organization_manage"})
    public ApiResponse<DepartmentEntity> create(@Valid @RequestBody DepartmentCreateRequest request) {
        return ApiResponse.success("部门已创建", departmentService.createDepartment(request));
    }

    @Operation(summary = "编辑部门", description = "改资料、换上级（移动子树）、调排序")
    @PutMapping("/{id}")
    @FeatureApi({"system_department_manage", "system_organization_manage"})
    public ApiResponse<DepartmentEntity> update(@PathVariable Long id,
                                                @Valid @RequestBody DepartmentUpdateRequest request) {
        return ApiResponse.success("部门已保存", departmentService.updateDepartment(id, request));
    }

    @Operation(summary = "删除部门", description = "存在下级部门或部门下还有用户时拒绝")
    @DeleteMapping("/{id}")
    @FeatureApi({"system_department_manage", "system_organization_manage"})
    public ApiResponse<Void> delete(@PathVariable Long id) {
        departmentService.deleteDepartment(id);
        return ApiResponse.success("部门已删除", null);
    }
}
