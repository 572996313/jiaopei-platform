package com.cornerstone.module.organization.dto;

import com.cornerstone.core.common.model.PageQuery;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 节次分页查询参数，GET /api/organizations/time-slots/page 使用。
 *
 * <p>机构/校区是范围参数，只作筛选，缺省机构回落为登录用户所属机构；查询区条件走
 * {@link PageQuery} 自带的 {@code conditions}（JSON 数组字符串），字段白名单来自
 * {@code QueryDefinition.open(TimeSlotEntity.class)}。</p>
 */
@Schema(description = "节次分页查询参数")
public class TimeSlotPageQuery extends PageQuery {

    @Schema(description = "机构ID，缺省取登录用户所属机构")
    private Long institutionId;

    @Schema(description = "校区ID，传时返回本校区与机构通用的节次")
    private Long campusId;

    public Long getInstitutionId() {
        return institutionId;
    }

    public void setInstitutionId(Long institutionId) {
        this.institutionId = institutionId;
    }

    public Long getCampusId() {
        return campusId;
    }

    public void setCampusId(Long campusId) {
        this.campusId = campusId;
    }
}