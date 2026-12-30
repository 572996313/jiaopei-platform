package com.cornerstone.module.organization.controller;

import com.cornerstone.core.system.feature.FeatureApi;
import com.cornerstone.core.common.api.ApiResponse;
import com.cornerstone.core.common.web.BatchDeleteRequest;
import com.cornerstone.module.organization.domain.entity.ClassroomEntity;
import com.cornerstone.module.organization.dto.ClassroomCreateRequest;
import com.cornerstone.module.organization.dto.ClassroomUpdateRequest;
import com.cornerstone.module.organization.service.ClassroomService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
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
