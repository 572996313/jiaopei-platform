package com.cornerstone.module.organization.controller;

import com.cornerstone.core.system.feature.FeatureApi;
import com.cornerstone.core.common.api.ApiResponse;
import com.cornerstone.core.common.model.ConditionQuery;
import com.cornerstone.core.common.web.BatchDeleteRequest;
import com.cornerstone.core.common.web.ExternalIdParser;
import com.cornerstone.module.organization.domain.entity.TermEntity;
import com.cornerstone.module.organization.dto.TermCreateRequest;
import com.cornerstone.module.organization.dto.TermUpdateRequest;
import com.cornerstone.module.organization.service.TermService;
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
@RequestMapping("/api/organizations/terms")
@Tag(name = "组织管理")
@FeatureApi({"campus-create", "campus-delete", "campus-edit", "classroom-create", "classroom-delete", "classroom-edit", "term-create", "term-delete", "term-edit", "time-slot-clean-references", "time-slot-create", "time-slot-delete", "time-slot-edit", "time-slot-generate", "time-slot-save", "time-slot-template-create", "time-slot-template-delete"})
public class TermController {

    private final TermService termService;

    public TermController(TermService termService) {
        this.termService = termService;
    }

    @Operation(summary = "获取学期列表",
        description = "全量数组接口，支持 conditions 筛选与服务端排序(sortField/sortOrder 或 sorts)；"
            + "不传排序时按学年倒序、开学日期升序")
    @GetMapping
    public ApiResponse<List<TermEntity>> list(@RequestParam(required = false) String institutionId,
                                              ConditionQuery query) {
        return ApiResponse.success("学期列表已加载",
            termService.listTerms(ExternalIdParser.parseOptional(institutionId, "institutionId"), query));
    }

    @Operation(summary = "创建学期")
    @PostMapping
    public ApiResponse<TermEntity> create(@Valid @RequestBody TermCreateRequest request) {
        return ApiResponse.success("学期已创建", termService.createTerm(request));
    }

    @Operation(summary = "更新学期")
    @PutMapping("/{id}")
    public ApiResponse<TermEntity> update(@PathVariable Long id,
                                          @Valid @RequestBody TermUpdateRequest request) {
        return ApiResponse.success("学期已更新", termService.updateTerm(id, request));
    }

    @Operation(summary = "删除学期")
    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        termService.deleteTerm(id);
        return ApiResponse.success("学期已删除", null);
    }

    @Operation(summary = "批量删除学期", description = "逐条复用单删守卫，任一失败整批回滚")
    @PostMapping("/batch-delete")
    public ApiResponse<Void> batchDelete(@Valid @RequestBody BatchDeleteRequest request) {
        termService.deleteBatch(request.ids());
        return ApiResponse.success("已删除 " + request.ids().size() + " 个学期", null);
    }
}
