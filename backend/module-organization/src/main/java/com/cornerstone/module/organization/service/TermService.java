package com.cornerstone.module.organization.service;

import com.cornerstone.core.common.model.ConditionQuery;
import com.cornerstone.module.organization.domain.entity.TermEntity;
import com.cornerstone.module.organization.dto.TermCreateRequest;
import com.cornerstone.module.organization.dto.TermUpdateRequest;
import java.util.List;

public interface TermService {

    /** 学期列表（全量数组）：支持 conditions 收窄与服务端排序（sortField/sortOrder 或 sorts） */
    List<TermEntity> listTerms(Long institutionId, ConditionQuery query);

    TermEntity createTerm(TermCreateRequest request);

    TermEntity updateTerm(Long id, TermUpdateRequest request);

    void deleteTerm(Long id);

    /** 批量删除：逐条复用单删守卫，任一失败整批回滚 */
    void deleteBatch(List<Long> ids);
}
