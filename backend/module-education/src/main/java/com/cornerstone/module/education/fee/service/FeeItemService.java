package com.cornerstone.module.education.fee.service;

import com.cornerstone.core.common.model.ConditionQuery;
import com.cornerstone.module.education.fee.domain.entity.FeeItemEntity;
import com.cornerstone.module.education.fee.dto.FeeItemCreateRequest;
import com.cornerstone.module.education.fee.dto.FeeItemUpdateRequest;
import java.util.List;

/** 收费项目维护。 */
public interface FeeItemService {

    /** 收费项目列表（全量数组）：支持 conditions 收窄与服务端排序（sortField/sortOrder 或 sorts） */
    List<FeeItemEntity> listItems(Long institutionId, String status, ConditionQuery query);

    FeeItemEntity createItem(FeeItemCreateRequest request);

    FeeItemEntity updateItem(Long id, FeeItemUpdateRequest request);

    void deleteItem(Long id);

    /** 批量删除：逐条复用单删守卫，任一失败整批回滚 */
    void deleteBatch(List<Long> ids);
}
