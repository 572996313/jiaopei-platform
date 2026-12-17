package com.cornerstone.module.organization.service;

import com.cornerstone.core.common.api.PageResult;
import com.cornerstone.module.organization.domain.entity.TimeSlotEntity;
import com.cornerstone.module.organization.dto.TimeSlotCreateRequest;
import com.cornerstone.module.organization.dto.TimeSlotPageQuery;
import com.cornerstone.module.organization.dto.TimeSlotUpdateRequest;
import java.util.List;

public interface TimeSlotService {

    /**
     * campusId 为空时返回该机构全部时间段；传了则只返回本校区的加上机构通用（campus_id 为空）的。
     * 查询区筛选走通用 conditions 协议（JSON 数组字符串，字段白名单来自
     * {@code QueryDefinition.open(TimeSlotEntity.class)}），只在范围之内进一步收窄。
     * 全量数组接口保留给时段模板页还原网格用；列表页走 {@link #pageTimeSlots} 分页。
     */
    List<TimeSlotEntity> listTimeSlots(Long operatorInstitutionId, Long institutionId, Long campusId,
                                       String conditions);

    /**
     * 列表页分页查询：范围与筛选口径同 {@link #listTimeSlots}，另支持客户端排序
     * （白名单来自整表开放定义），未传排序时按星期、排序号、开始时间升序。
     */
    PageResult<TimeSlotEntity> pageTimeSlots(Long operatorInstitutionId, TimeSlotPageQuery query);

    TimeSlotEntity createTimeSlot(Long operatorInstitutionId, TimeSlotCreateRequest request);

    TimeSlotEntity updateTimeSlot(Long operatorInstitutionId, Long id, TimeSlotUpdateRequest request);

    void deleteTimeSlot(Long operatorInstitutionId, Long id);
}
