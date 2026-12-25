package com.cornerstone.module.organization.controller;

import com.cornerstone.core.auth.annotation.DataScope;
import com.cornerstone.core.system.feature.FeatureApi;
import com.cornerstone.core.auth.context.AuthContext;
import com.cornerstone.core.common.api.ApiResponse;
import com.cornerstone.core.common.model.ConditionQuery;
import com.cornerstone.core.common.web.BatchDeleteRequest;
import com.cornerstone.core.common.web.ExternalIdParser;
import com.cornerstone.module.organization.domain.entity.ClassroomEntity;
import com.cornerstone.module.organization.dto.ClassroomCreateRequest;
import com.cornerstone.module.organization.dto.ClassroomUpdateRequest;
import com.cornerstone.module.organization.service.ClassroomService;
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
@RequestMapping("/api/organizations/classrooms")
@Tag(name = "组织管理")
@FeatureApi({"campus-create", "campus-delete", "campus-edit", "classroom-create", "classroom-delete", "classroom-edit", "term-create", "term-delete", "term-edit", "time-slot-clean-references", "time-slot-create", "time-slot-delete", "time-slot-edit", "time-slot-generate", "time-slot-save", "time-slot-template-create", "time-slot-template-delete"})
public class ClassroomController {

    private final ClassroomService classroomService;

    public ClassroomController(ClassroomService classroomService) {
        this.classroomService = classroomService;
    }

    @Operation(summary = "获取教室列表",
        description = "全量数组接口，支持 conditions 筛选与服务端排序(sortField/sortOrder 或 sorts)；"
            + "不传排序时按校区、教室编码升序")
    @GetMapping
    @DataScope(resources = OrganizationDataScopeResources.CLASSROOM)
    public ApiResponse<List<ClassroomEntity>> list(@RequestParam(required = false) String campusId,
                                                   ConditionQuery query) {
        // 机构只认登录态：不传 campusId 时按本机构全部校区汇总，绝不允许拿它读别家的教室
        return ApiResponse.success("教室列表已加载", classroomService.listClassrooms(
            AuthContext.requireUser().orgId(), ExternalIdParser.parseOptional(campusId, "campusId"), query));
    }

    @Operation(summary = "创建教室")
    @PostMapping
    public ApiResponse<ClassroomEntity> create(@Valid @RequestBody ClassroomCreateRequest request) {
        return ApiResponse.success("教室已创建", classroomService.createClassroom(request));
    }

    @Operation(summary = "更新教室")
    @PutMapping("/{id}")
    public ApiResponse<ClassroomEntity> update(@PathVariable Long id,
                                               @Valid @RequestBody ClassroomUpdateRequest request) {
        return ApiResponse.success("教室已更新", classroomService.updateClassroom(id, request));
    }

    @Operation(summary = "删除教室")
    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        classroomService.deleteClassroom(id);
        return ApiResponse.success("教室已删除", null);
    }

    @Operation(summary = "批量删除教室", description = "逐条复用单删守卫，任一失败整批回滚")
    @PostMapping("/batch-delete")
    public ApiResponse<Void> batchDelete(@Valid @RequestBody BatchDeleteRequest request) {
        classroomService.deleteBatch(request.ids());
        return ApiResponse.success("已删除 " + request.ids().size() + " 间教室", null);
    }
}
