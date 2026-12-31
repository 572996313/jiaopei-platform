package com.cornerstone.core.tenant.controller;

import com.cornerstone.core.system.feature.FeatureApi;
import com.cornerstone.core.common.api.ApiResponse;
import com.cornerstone.core.tenant.domain.InstitutionEntity;
import com.cornerstone.core.tenant.dto.InstitutionCreateRequest;
import com.cornerstone.core.tenant.dto.InstitutionOptionView;
import com.cornerstone.core.tenant.dto.InstitutionTreeNodeView;
import com.cornerstone.core.tenant.dto.InstitutionUpdateRequest;
import com.cornerstone.core.tenant.service.InstitutionService;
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
@RequestMapping("/api/organizations/institutions")
@Tag(name = "组织管理")
public class InstitutionController {

    private final InstitutionService institutionService;

    public InstitutionController(InstitutionService institutionService) {
        this.institutionService = institutionService;
    }

    @Operation(summary = "获取机构列表", description = "登录即可；平台管理员返回全量，其他账号只返回本机构")
    @GetMapping
    public ApiResponse<List<InstitutionEntity>> list() {
        return ApiResponse.success("机构列表已加载", institutionService.listInstitutions());
    }

    @Operation(summary = "获取组织下拉选项",
        description = "登录即可；只返回 id/编码/名称，平台管理员返回全量，其他账号只返回本机构。"
            + "同时登记为数据源 organizations，供列表配置与各业务表单统一使用")
    @GetMapping("/options")
    public ApiResponse<List<InstitutionOptionView>> options(
        @RequestParam(required = false) String keyword) {
        return ApiResponse.success("组织选项已加载", institutionService.listInstitutionOptions(keyword));
    }

    @Operation(summary = "获取组织架构树",
        description = "平台管理员返回全量；其他账号只返回自己所在节点及其子树。"
            + "keyword 按组织名称模糊匹配，命中节点会连同其祖先一并返回")
    @GetMapping("/tree")
    @FeatureApi({"system_department", "system_organization"})
    public ApiResponse<List<InstitutionTreeNodeView>> tree(
        @RequestParam(required = false) String keyword) {
        return ApiResponse.success("组织架构已加载", institutionService.listInstitutionTree(keyword));
    }

    @Operation(summary = "获取组织详情",
        description = "编辑弹窗回填用；平台管理员可查任意节点，其他账号只能查自己所在节点及其子树")
    @GetMapping("/{id}")
    @FeatureApi({"system_department", "system_organization"})
    public ApiResponse<InstitutionEntity> detail(@PathVariable Long id) {
        return ApiResponse.success("组织详情已加载", institutionService.getInstitution(id));
    }

    @Operation(summary = "创建机构")
    @PostMapping
    @FeatureApi({"system_department_manage", "system_organization_manage"})
    public ApiResponse<InstitutionEntity> create(@Valid @RequestBody InstitutionCreateRequest request) {
        return ApiResponse.success("机构已创建", institutionService.createInstitution(request));
    }

    @Operation(summary = "编辑组织节点", description = "改资料、换上级（移动子树）、调排序；仅平台管理员可用")
    @PutMapping("/{id}")
    @FeatureApi({"system_department_manage", "system_organization_manage"})
    public ApiResponse<InstitutionEntity> update(@PathVariable Long id,
                                                 @Valid @RequestBody InstitutionUpdateRequest request) {
        return ApiResponse.success("组织节点已保存", institutionService.updateInstitution(id, request));
    }

    @Operation(summary = "删除组织节点", description = "存在下级组织、部门、用户或业务数据引用时拒绝；仅平台管理员可用")
    @DeleteMapping("/{id}")
    @FeatureApi({"system_department_manage", "system_organization_manage"})
    public ApiResponse<Void> delete(@PathVariable Long id) {
        institutionService.deleteInstitution(id);
        return ApiResponse.success("组织已删除", null);
    }
}
