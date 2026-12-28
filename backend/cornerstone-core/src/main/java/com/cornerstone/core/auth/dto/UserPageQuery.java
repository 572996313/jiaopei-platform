package com.cornerstone.core.auth.dto;

import com.cornerstone.core.common.model.PageQuery;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 用户分页查询参数,GET /api/system/users/page 使用。
 */
@Schema(description = "用户分页查询参数")
public class UserPageQuery extends PageQuery {

    @Schema(description = "关键字,模糊匹配账号/显示名称/手机号")
    private String keyword;

    @Schema(description = "状态(active=启用,disabled=停用)", allowableValues = {"active", "disabled"})
    private String status;

    @Schema(description = "机构 ID,精确匹配")
    private Long institutionId;

    /**
     * 部门 ID,含下级部门(按 dept_path 前缀展开)。
     *
     * <p>左树点部门节点时的筛选口径:点父部门要看到挂在子部门的账号,否则部门树形同虚设。
     * 子树在 SQL 里按当前路径展开,部门被移动后立即生效。</p>
     */
    @Schema(description = "部门 ID,含下级部门")
    private Long departmentId;

    /** 「未分配部门」节点:只看 department_id 为空的账号,与 departmentId 互斥(优先本开关) */
    @Schema(description = "只看未分配部门的账号")
    private Boolean unassignedDepartment;

    /**
     * 左树复合节点键,格式 inst:{机构ID} / dept:{部门ID} / unassigned:{机构ID}。
     *
     * <p>scope-tree 端点的选中节点原样回传,服务端解析成机构/部门/未分配三种收窄;
     * 与 institutionId/departmentId/unassignedDepartment 平铺参数并存,后者保留供
     * 旧调用方与小程序账号页使用。scopeKey 有值时优先于平铺参数。</p>
     */
    @Schema(description = "左树复合节点键(inst:{id}/dept:{id}/unassigned:{id})")
    private String scopeKey;

    /** 注册来源(ADMIN/WECHAT_MINIAPP/INVITATION_CODE),小程序账号页固定传 WECHAT_MINIAPP */
    @Schema(description = "注册来源", allowableValues = {"ADMIN", "WECHAT_MINIAPP", "INVITATION_CODE"})
    private String registerSource;

    public String getKeyword() {
        return keyword;
    }

    public void setKeyword(String keyword) {
        this.keyword = keyword;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Long getInstitutionId() {
        return institutionId;
    }

    public void setInstitutionId(Long institutionId) {
        this.institutionId = institutionId;
    }

    public Long getDepartmentId() {
        return departmentId;
    }

    public void setDepartmentId(Long departmentId) {
        this.departmentId = departmentId;
    }

    public Boolean getUnassignedDepartment() {
        return unassignedDepartment;
    }

    public void setUnassignedDepartment(Boolean unassignedDepartment) {
        this.unassignedDepartment = unassignedDepartment;
    }

    public String getScopeKey() {
        return scopeKey;
    }

    public void setScopeKey(String scopeKey) {
        this.scopeKey = scopeKey;
    }

    public String getRegisterSource() {
        return registerSource;
    }

    public void setRegisterSource(String registerSource) {
        this.registerSource = registerSource;
    }
}
