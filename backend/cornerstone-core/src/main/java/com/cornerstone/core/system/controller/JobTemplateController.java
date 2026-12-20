package com.cornerstone.core.system.controller;

import com.cornerstone.core.common.api.ApiResponse;
import com.cornerstone.core.system.dto.JobTemplateSaveRequest;
import com.cornerstone.core.system.dto.JobTemplateScopeOptionView;
import com.cornerstone.core.system.dto.JobTemplateView;
import com.cornerstone.core.system.feature.FeatureManaged;
import com.cornerstone.core.system.service.JobTemplateService;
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
import org.springframework.web.bind.annotation.RestController;

/**
 * 岗位模板维护：把典型岗位的「页面 + 功能 + 数据范围」组合预置成模板，建角色或已有角色一键套用。
 *
 * <p>本控制器的接口访问由功能权限链路判定（{@link FeatureManaged}）：平台管理员直通，
 * 其他角色需要在角色授权里获得「岗位模板 → 维护岗位模板」；读取类接口同时绑定到
 * 「角色管理 → 授权页面与按钮」，让业务员在角色管理里套用模板时也能加载模板列表。</p>
 */
@RestController
@RequestMapping("/api/system/job-templates")
@Tag(name = "岗位模板", description = "维护岗位模板（页面、功能与数据范围组合），角色可一键套用")
@FeatureManaged
public class JobTemplateController {

    private final JobTemplateService jobTemplateService;

    public JobTemplateController(JobTemplateService jobTemplateService) {
        this.jobTemplateService = jobTemplateService;
    }

    @GetMapping
    @Operation(summary = "岗位模板列表", description = "返回全部岗位模板及其页面、功能与数据范围档位")
    public ApiResponse<List<JobTemplateView>> list() {
        return ApiResponse.success("岗位模板列表已加载", jobTemplateService.list());
    }

    @GetMapping("/scope-options")
    @Operation(summary = "岗位模板数据范围可选项", description = "返回各维度可选的数据范围档位（不含需要选节点的自定义档）")
    public ApiResponse<List<JobTemplateScopeOptionView>> scopeOptions() {
        return ApiResponse.success("数据范围可选项已加载", jobTemplateService.scopeOptions());
    }

    @GetMapping("/{id}")
    @Operation(summary = "岗位模板详情", description = "返回单个岗位模板及其页面、功能与数据范围档位")
    public ApiResponse<JobTemplateView> detail(@PathVariable Long id) {
        return ApiResponse.success("岗位模板已加载", jobTemplateService.detail(id));
    }

    @PostMapping
    @Operation(summary = "新建岗位模板", description = "新建岗位模板并保存页面、功能与数据范围档位")
    public ApiResponse<JobTemplateView> create(@Valid @RequestBody JobTemplateSaveRequest request) {
        return ApiResponse.success("岗位模板已创建", jobTemplateService.create(request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "编辑岗位模板", description = "修改岗位模板名称、说明、页面、功能与数据范围档位")
    public ApiResponse<JobTemplateView> update(@PathVariable Long id,
                                               @Valid @RequestBody JobTemplateSaveRequest request) {
        return ApiResponse.success("岗位模板已保存", jobTemplateService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除岗位模板", description = "删除岗位模板；内置模板不允许删除，请改为停用")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        jobTemplateService.delete(id);
        return ApiResponse.success("岗位模板已删除", null);
    }
}
