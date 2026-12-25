package com.cornerstone.module.organization.controller;

import com.cornerstone.core.auth.annotation.DataScope;
import com.cornerstone.core.system.feature.FeatureApi;
import com.cornerstone.core.auth.context.AuthContext;
import com.cornerstone.core.common.api.ApiResponse;
import com.cornerstone.core.common.api.PageResult;
import com.cornerstone.core.common.model.ConditionQuery;
import com.cornerstone.core.common.web.ExternalIdParser;
import com.cornerstone.module.organization.domain.entity.TimeSlotEntity;
import com.cornerstone.module.organization.dto.TimeSlotCreateRequest;
import com.cornerstone.module.organization.dto.TimeSlotPageQuery;
import com.cornerstone.module.organization.dto.TimeSlotUpdateRequest;
import com.cornerstone.module.organization.service.TimeSlotService;
import com.cornerstone.module.organization.service.support.OrganizationDataScopeResources;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springdoc.core.annotations.ParameterObject;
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
@RequestMapping("/api/organizations/time-slots")
@Tag(name = "组织管理")
@FeatureApi({"campus-create", "campus-delete", "campus-edit", "classroom-create", "classroom-delete", "classroom-edit", "term-create", "term-delete", "term-edit", "time-slot-clean-references", "time-slot-create", "time-slot-delete", "time-slot-edit", "time-slot-generate", "time-slot-save", "time-slot-template-create", "time-slot-template-delete"})
public class TimeSlotController {

    private final TimeSlotService timeSlotService;

    public TimeSlotController(TimeSlotService timeSlotService) {
        this.timeSlotService = timeSlotService;
    }

    @Operation(summary = "获取时间段列表",
        description = "全量数组接口,保留给时段模板页还原网格用。按机构筛选(仅限登录用户所属机构);"
            + "传 campusId 时只返回该校区的时间段与机构通用时间段(campus_id 为空),不传返回该机构全部。"
            + "查询区筛选走通用 conditions 协议(JSON 数组字符串,如 "
            + "[{\"field\":\"status\",\"op\":\"eq\",\"value\":\"active\"}]):字段白名单由实体整表开放自动推导"
            + "(来源 templateId 按 isNull 判断手工新增、星期 weekday、类型 slotType、状态 status 等),"
            + "只在该机构/校区范围之内收窄")
    @GetMapping
    @DataScope(resources = OrganizationDataScopeResources.TIME_SLOT)
    public ApiResponse<List<TimeSlotEntity>> list(@RequestParam(required = false) String institutionId,
                                                 @RequestParam(required = false) String campusId,
                                                 ConditionQuery query) {
        Long operatorInstitutionId = AuthContext.requireUser().orgId();
        return ApiResponse.success("时间段列表已加载",
            timeSlotService.listTimeSlots(operatorInstitutionId,
                ExternalIdParser.parseOptional(institutionId, "institutionId"),
                ExternalIdParser.parseOptional(campusId, "campusId"),
                query.getConditions()));
    }

    @Operation(summary = "时间段分页列表",
        description = "列表页使用的分页接口:范围与 conditions 筛选口径同全量列表,另支持按白名单字段排序"
            + "(sortField/sortOrder 或 sorts);不传排序时按星期、排序号、开始时间升序")
    @GetMapping("/page")
    @DataScope(resources = OrganizationDataScopeResources.TIME_SLOT)
    public ApiResponse<PageResult<TimeSlotEntity>> page(@Valid @ParameterObject TimeSlotPageQuery query) {
        return ApiResponse.success("时间段分页列表已加载",
            timeSlotService.pageTimeSlots(AuthContext.requireUser().orgId(), query));
    }

    @Operation(summary = "创建时间段")
    @PostMapping
    public ApiResponse<TimeSlotEntity> create(@Valid @RequestBody TimeSlotCreateRequest request) {
        return ApiResponse.success("时间段已创建",
            timeSlotService.createTimeSlot(AuthContext.requireUser().orgId(), request));
    }

    @Operation(summary = "更新时间段")
    @PutMapping("/{id}")
    public ApiResponse<TimeSlotEntity> update(@PathVariable Long id,
                                              @Valid @RequestBody TimeSlotUpdateRequest request) {
        return ApiResponse.success("时间段已更新",
            timeSlotService.updateTimeSlot(AuthContext.requireUser().orgId(), id, request));
    }

    @Operation(summary = "删除时间段",
        description = "未被排课引用时物理删除;被引用时拒绝并在提示里给出引用数与其中已删除课次的数量,"
            + "只剩已删除课次引用时可到「查看引用」清理后再删,否则请改为停用")
    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        timeSlotService.deleteTimeSlot(AuthContext.requireUser().orgId(), id);
        return ApiResponse.success("时间段已删除", null);
    }
}
