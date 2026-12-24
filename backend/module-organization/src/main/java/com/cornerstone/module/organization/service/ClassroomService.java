package com.cornerstone.module.organization.service;

import com.cornerstone.core.common.model.ConditionQuery;
import com.cornerstone.module.organization.domain.entity.ClassroomEntity;
import com.cornerstone.module.organization.dto.ClassroomCreateRequest;
import com.cornerstone.module.organization.dto.ClassroomUpdateRequest;
import java.util.List;

public interface ClassroomService {

    /**
     * 教室列表。
     *
     * @param operatorInstitutionId 当前登录账号所属机构，必填；教室表没有机构列，靠本校区的 id 集合收窄
     * @param campusId 校区收窄，传空=本机构全部校区
     * @param query 通用查询参数：conditions 收窄与服务端排序（sortField/sortOrder 或 sorts）
     */
    List<ClassroomEntity> listClassrooms(Long operatorInstitutionId, Long campusId, ConditionQuery query);

    ClassroomEntity createClassroom(ClassroomCreateRequest request);

    ClassroomEntity updateClassroom(Long id, ClassroomUpdateRequest request);

    void deleteClassroom(Long id);

    /** 批量删除：逐条复用单删守卫，任一失败整批回滚 */
    void deleteBatch(List<Long> ids);
}
