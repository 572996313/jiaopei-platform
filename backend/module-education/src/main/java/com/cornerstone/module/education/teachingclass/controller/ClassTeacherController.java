package com.cornerstone.module.education.teachingclass.controller;

import com.cornerstone.core.system.feature.FeatureApi;
import com.cornerstone.core.common.api.ApiResponse;
import com.cornerstone.core.common.web.ExternalIdParser;
import com.cornerstone.module.education.domain.entity.ClassTeacherEntity;
import com.cornerstone.module.education.teachingclass.dto.ClassTeacherCreateRequest;
import com.cornerstone.module.education.teachingclass.service.ClassTeacherService;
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
@RequestMapping({"/api/education/class-teachers", "/api/education/class_teacher"})
@Tag(name = "教务管理")
@FeatureApi({"class-create", "class-delete", "class-edit", "class-primary-teacher-set", "class-teacher-create", "class-teacher-delete", "class-teacher-edit", "roster-create", "roster-remove"})
public class ClassTeacherController {

    private final ClassTeacherService classTeacherService;

    public ClassTeacherController(ClassTeacherService classTeacherService) {
        this.classTeacherService = classTeacherService;
    }

    @Operation(summary = "获取班级教师列表")
    @GetMapping
    public ApiResponse<List<ClassTeacherEntity>> list(@RequestParam(required = false) String classId,
                                                      @RequestParam(required = false) String teacherId) {
        return ApiResponse.success("班级教师列表已加载", classTeacherService.listClassTeachers(
            ExternalIdParser.parseOptional(classId, "classId"),
            ExternalIdParser.parseOptional(teacherId, "teacherId")
        ));
    }

    @Operation(summary = "创建班级教师")
    @PostMapping
    public ApiResponse<ClassTeacherEntity> create(@Valid @RequestBody ClassTeacherCreateRequest request) {
        return ApiResponse.success("班级教师已创建", classTeacherService.createClassTeacher(request));
    }

    @Operation(summary = "更新班级教师")
    @PutMapping("/{id}")
    public ApiResponse<ClassTeacherEntity> update(@PathVariable Long id,
                                                  @Valid @RequestBody ClassTeacherCreateRequest request) {
        return ApiResponse.success("班级教师已更新", classTeacherService.updateClassTeacher(id, request));
    }

    @Operation(summary = "删除班级教师")
    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        classTeacherService.deleteClassTeacher(id);
        return ApiResponse.success("班级教师已删除", null);
    }
}
