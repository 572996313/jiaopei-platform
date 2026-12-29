package com.cornerstone.core.system.dto;

import com.cornerstone.core.common.model.ConditionQuery;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 通用列表全量查询参数（page_json.paged=false）：条件与排序协议沿用
 * {@link ConditionQuery}，额外收口通用列表固定过滤会用到的常用参数。
 */
@Schema(description = "通用列表全量查询参数")
public class GenericListConditionQuery extends ConditionQuery {

    @Schema(description = "机构ID；固定过滤含 PARAM_EQ(institutionId) 或 ORG_SCOPE 时使用")
    private String institutionId;

    @Schema(description = "状态；固定过滤含 PARAM_EQ(status) 时使用")
    private String status;

    @Schema(description = "关键字模糊搜索，匹配字段由列表配置 query_json 的 keywordFields 声明")
    private String keyword;

    public String getInstitutionId() {
        return institutionId;
    }

    public void setInstitutionId(String institutionId) {
        this.institutionId = institutionId;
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
