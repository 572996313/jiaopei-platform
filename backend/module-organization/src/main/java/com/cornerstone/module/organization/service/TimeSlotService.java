package com.cornerstone.module.organization.service;

import com.cornerstone.module.organization.domain.entity.TimeSlotEntity;
import com.cornerstone.module.organization.dto.TimeSlotCreateRequest;
import com.cornerstone.module.organization.dto.TimeSlotUpdateRequest;
import java.util.List;

public interface TimeSlotService {

    /**
     * campusId 为空时返回该机构全部时间段；传了则只返回本校区的加上机构通用（campus_id 为空）的。
     * 查询区筛选走通用 conditions 协议（JSON 数组字符串，字段白名单来自
     * {@code QueryDefinition.open(TimeSlotEntity.class)}），只在范围之内进一步收窄。
     * 全量数组接口保留给时段模板页还原网格用；节次明细列表页走通用列表分页接口。
     */
    List<TimeSlotEntity> listTimeSlots(Long operatorInstitutionId, Long institutionId, Long campusId,
                                       String conditions);

    TimeSlotEntity createTimeSlot(Long operatorInstitutionId, TimeSlotCreateRequest request);

    TimeSlotEntity updateTimeSlot(Long operatorInstitutionId, Long id, TimeSlotUpdateRequest request);

    void deleteTimeSlot(Long operatorInstitutionId, Long id);
}
