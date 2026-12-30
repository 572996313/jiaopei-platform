package com.cornerstone.module.organization.service;

import com.cornerstone.module.organization.domain.entity.ClassroomEntity;
import com.cornerstone.module.organization.dto.ClassroomCreateRequest;
import com.cornerstone.module.organization.dto.ClassroomUpdateRequest;
import java.util.List;

public interface ClassroomService {

    ClassroomEntity createClassroom(ClassroomCreateRequest request);

    ClassroomEntity updateClassroom(Long id, ClassroomUpdateRequest request);

    void deleteClassroom(Long id);

    /** 批量删除：逐条复用单删守卫，任一失败整批回滚 */
    void deleteBatch(List<Long> ids);
}
