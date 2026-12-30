package com.cornerstone.core.system.controller;

import com.cornerstone.core.common.api.ApiResponse;
import com.cornerstone.core.system.dto.UpgradeDeviationSaveRequest;
import com.cornerstone.core.system.dto.UpgradeDeviationView;
import com.cornerstone.core.system.dto.UpgradeProjectSaveRequest;
import com.cornerstone.core.system.dto.UpgradeProjectView;
import com.cornerstone.core.system.feature.FeatureManaged;
import com.cornerstone.core.system.service.UpgradeGovernanceService;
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

/**
 * 升级治理二期：项目台账与项目偏差登记。
 *
 * <p>本控制器的接口访问由功能权限链路判定（{@link FeatureManaged}）：平台管理员直通，
 * 其他角色需要在角色授权里获得「项目台账」页；接口绑定由
 * {@code UpgradeGovernanceFeatureRegistrar} 启动时幂等补齐。项目列表与偏差列表接口
 * 同时绑定到「升级工单」页功能，供建单弹窗选择项目与核对时查看偏差。</p>
 */
@RestController
@RequestMapping("/api/system/upgrade-projects")
@Tag(name = "升级治理-项目台账", description = "登记要升级的项目、当前迁移版本与项目偏差台账")
@FeatureManaged
public class UpgradeProjectController {

    private final UpgradeGovernanceService governanceService;

    public UpgradeProjectController(UpgradeGovernanceService governanceService) {
        this.governanceService = governanceService;
    }

    @GetMapping
    @Operation(summary = "项目台账列表", description = "按编码/名称关键字与状态查询项目，带偏差登记条数")
    public ApiResponse<List<UpgradeProjectView>> list(
        @RequestParam(required = false) String keyword,
        @RequestParam(required = false) String status) {
        return ApiResponse.success("项目台账已加载", governanceService.listProjects(keyword, status));
    }

    @PostMapping
    @Operation(summary = "新建项目", description = "登记一个要升级的项目及其当前 app/core 轨迁移版本")
    public ApiResponse<UpgradeProjectView> create(@Valid @RequestBody UpgradeProjectSaveRequest request) {
        return ApiResponse.success("项目已创建", governanceService.createProject(request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "编辑项目", description = "修改项目编码、名称、当前版本、状态与备注")
    public ApiResponse<UpgradeProjectView> update(@PathVariable Long id,
                                                  @Valid @RequestBody UpgradeProjectSaveRequest request) {
        return ApiResponse.success("项目已保存", governanceService.updateProject(id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除项目", description = "删除项目及其偏差登记；存在进行中的升级工单时拒绝")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        governanceService.deleteProject(id);
        return ApiResponse.success("项目已删除", null);
    }

    @GetMapping("/{id}/deviations")
    @Operation(summary = "项目偏差登记列表", description = "查询项目上登记过的表结构/配置/代码偏差")
    public ApiResponse<List<UpgradeDeviationView>> listDeviations(@PathVariable Long id) {
        return ApiResponse.success("偏差登记已加载", governanceService.listDeviations(id));
    }

    @PostMapping("/{id}/deviations")
    @Operation(summary = "新增项目偏差登记", description = "登记项目上对产品资产做过的手工改动（表结构/配置/代码）")
    public ApiResponse<UpgradeDeviationView> addDeviation(@PathVariable Long id,
                                                          @Valid @RequestBody UpgradeDeviationSaveRequest request) {
        return ApiResponse.success("偏差登记已保存", governanceService.addDeviation(id, request));
    }

    @DeleteMapping("/{id}/deviations/{deviationId}")
    @Operation(summary = "删除项目偏差登记", description = "删除一条项目偏差登记")
    public ApiResponse<Void> deleteDeviation(@PathVariable Long id, @PathVariable Long deviationId) {
        governanceService.deleteDeviation(id, deviationId);
        return ApiResponse.success("偏差登记已删除", null);
    }
}
