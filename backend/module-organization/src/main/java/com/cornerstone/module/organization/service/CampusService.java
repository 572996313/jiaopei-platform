package com.cornerstone.module.organization.service;

import com.cornerstone.core.common.model.ConditionQuery;
import com.cornerstone.module.organization.domain.entity.CampusEntity;
import com.cornerstone.module.organization.dto.CampusCreateRequest;
import com.cornerstone.module.organization.dto.CampusUpdateRequest;
import java.util.List;

public interface CampusService {

    /** 校区列表（全量数组）：支持 conditions 收窄与服务端排序（sortField/sortOrder 或 sorts） */
    List<CampusEntity> listCampuses(Long institutionId, ConditionQuery query);

    CampusEntity createCampus(CampusCreateRequest request);

    CampusEntity updateCampus(Long id, CampusUpdateRequest request);

    void deleteCampus(Long id);

    /** 批量删除：逐条复用单删守卫，任一失败整批回滚 */
    void deleteBatch(List<Long> ids);
}
