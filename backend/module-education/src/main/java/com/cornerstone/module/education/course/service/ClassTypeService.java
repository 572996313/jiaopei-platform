package com.cornerstone.module.education.course.service;

import com.cornerstone.core.common.model.ConditionQuery;
import com.cornerstone.module.education.course.dto.ClassTypeCreateRequest;
import com.cornerstone.module.education.course.dto.ClassTypeUpdateRequest;
import com.cornerstone.module.education.domain.entity.ClassTypeEntity;
import java.util.List;

public interface ClassTypeService {

    /** 班型列表（全量数组）：支持 conditions 收窄与服务端排序（sortField/sortOrder 或 sorts） */
    List<ClassTypeEntity> listClassTypes(Long institutionId, ConditionQuery query);

    ClassTypeEntity createClassType(ClassTypeCreateRequest request);

    ClassTypeEntity updateClassType(Long id, ClassTypeUpdateRequest request);

    void deleteClassType(Long id);

    /** 批量删除：逐条复用单删守卫，任一失败整批回滚 */
    void deleteBatch(List<Long> ids);
}
