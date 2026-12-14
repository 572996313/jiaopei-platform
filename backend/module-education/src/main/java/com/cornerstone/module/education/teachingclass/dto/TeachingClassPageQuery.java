package com.cornerstone.module.education.teachingclass.dto;

import com.cornerstone.core.common.model.PageQuery;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 班级分页查询参数，GET /api/education/classes/page 使用。
 *
 * <p>机构/校区是安全边界：机构由 {@code InstitutionScopeGuard} 解析，校区白名单由
 * {@code CampusScopeGuard} 强制附加；客户端传的 campusId 只是额外收窄，不能放宽范围。</p>
 */
@Schema(description = "班级分页查询参数")
public class TeachingClassPageQuery extends PageQuery {

    @Schema(description = "机构 ID，精确匹配")
    private Long institutionId;

    @Schema(description = "校区 ID，精确匹配")
    private Long campusId;

    @Schema(description = "学期 ID，精确匹配")
    private Long termId;

    @Schema(description = "课程 ID，精确匹配")
    private Long courseId;

    @Schema(description = "班型 ID，精确匹配")
    private Long classTypeId;

    @Schema(description = "状态(planning=规划中,active=启用,inactive=停用,closed=已结课)",
            allowableValues = {"planning", "active", "inactive", "closed"})
    private String status;

    @Schema(description = "关键字，模糊匹配班级编码/名称")
    private String keyword;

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

    public Long getTermId() {
        return termId;
    }

    public void setTermId(Long termId) {
        this.termId = termId;
    }

    public Long getCourseId() {
        return courseId;
    }

    public void setCourseId(Long courseId) {
        this.courseId = courseId;
    }

    public Long getClassTypeId() {
        return classTypeId;
    }

    public void setClassTypeId(Long classTypeId) {
        this.classTypeId = classTypeId;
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
