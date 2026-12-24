package com.cornerstone.core.system.dto;

import com.cornerstone.core.common.model.PageQuery;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 通用列表分页查询参数：分页协议沿用 {@link PageQuery}，
 * 额外收口通用列表固定过滤会用到的常用参数。
 */
@Schema(description = "通用列表分页查询参数")
public class GenericListPageQuery extends PageQuery {

    @Schema(description = "机构ID；固定过滤含 PARAM_EQ(institutionId) 或 ORG_SCOPE 时使用")
    private String institutionId;

    @Schema(description = "下级范围ID；前置校验 hook 需要按该范围收窄时使用")
    private String campusId;

    @Schema(description = "状态；固定过滤含 PARAM_EQ(status) 时使用")
    private String status;

    @Schema(description = "关键字模糊搜索，候选字段由实体 @QueryField(keyword=true) 声明")
    private String keyword;

    public String getInstitutionId() {
        return institutionId;
    }

    public void setInstitutionId(String institutionId) {
        this.institutionId = institutionId;
    }

    public String getCampusId() {
        return campusId;
    }

    public void setCampusId(String campusId) {
        this.campusId = campusId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getKeyword() {
        return keyword;
    }

    public void setKeyword(String keyword) {
        this.keyword = keyword;
    }
}
