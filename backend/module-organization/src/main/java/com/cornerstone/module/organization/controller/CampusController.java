package com.cornerstone.module.organization.controller;

import com.cornerstone.core.auth.annotation.DataScope;
import com.cornerstone.core.system.feature.FeatureApi;
import com.cornerstone.core.common.api.ApiResponse;
import com.cornerstone.core.common.model.ConditionQuery;
import com.cornerstone.core.common.web.BatchDeleteRequest;
import com.cornerstone.module.organization.domain.entity.CampusEntity;
import com.cornerstone.module.organization.dto.CampusCreateRequest;
import com.cornerstone.module.organization.dto.CampusUpdateRequest;
import com.cornerstone.module.organization.service.CampusService;
import com.cornerstone.module.organization.service.support.OrganizationDataScopeResources;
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
@RequestMapping("/api/organizations/campuses")
@Tag(name = "组织管理")
@FeatureApi({"campus-create", "campus-delete", "campus-edit", "classroom-create", "classroom-delete", "classroom-edit", "term-create", "term-delete", "term-edit", "time-slot-clean-references", "time-slot-create", "time-slot-delete", "time-slot-edit", "time-slot-generate", "time-slot-save", "time-slot-template-create", "time-slot-template-delete"})
public class CampusController {

    private final CampusService campusService;

    public CampusController(CampusService campusService) {
        this.campusService = campusService;
    }

    @Operation(summary = "获取校区列表",
        description = "全量数组接口，支持 conditions 筛选与服务端排序(sortField/sortOrder 或 sorts)；"
            + "不传排序时按排序号、校区编码升序")
    @GetMapping
    @DataScope(resources = OrganizationDataScopeResources.CAMPUS)
    public ApiResponse<List<CampusEntity>> list(@RequestParam(required = false) Long institutionId,
                                                ConditionQuery query) {
        return ApiResponse.success("校区列表已加载", campusService.listCampuses(institutionId, query));
    }

    @Operation(summary = "创建校区")
    @PostMapping
    public ApiResponse<CampusEntity> create(@Valid @RequestBody CampusCreateRequest request) {
        return ApiResponse.success("校区已创建", campusService.createCampus(request));
    }

    @Operation(summary = "更新校区")
    @PutMapping("/{id}")
    public ApiResponse<CampusEntity> update(@PathVariable Long id,
                                            @Valid @RequestBody CampusUpdateRequest request) {
        return ApiResponse.success("校区已更新", campusService.updateCampus(id, request));
    }

    @Operation(summary = "删除校区")
    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        campusService.deleteCampus(id);
        return ApiResponse.success("校区已删除", null);
    }

    @Operation(summary = "批量删除校区", description = "逐条复用单删守卫，任一失败整批回滚")
    @PostMapping("/batch-delete")
    public ApiResponse<Void> batchDelete(@Valid @RequestBody BatchDeleteRequest request) {
        campusService.deleteBatch(request.ids());
        return ApiResponse.success("已删除 " + request.ids().size() + " 个校区", null);
    }
}
