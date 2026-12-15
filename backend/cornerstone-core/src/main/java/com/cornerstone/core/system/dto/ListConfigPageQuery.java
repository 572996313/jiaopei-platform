package com.cornerstone.core.system.dto;

import com.cornerstone.core.common.model.PageQuery;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 列表配置分页查询参数,GET /api/system/list-configs/page 使用。
 */
@Schema(description = "列表配置分页查询参数")
public class ListConfigPageQuery extends PageQuery {

    @Schema(description = "关键字,模糊匹配资源编码/资源名称/备注")
    private String keyword;

    /**
     * 左树选中节点的菜单编码。目录节点会展开成其下所有页面节点的编码,
     * 页面节点只匹配自己;编码不存在(菜单已删除)时返回空页。
     */
    @Schema(description = "左树选中的菜单编码;目录节点包含其下所有页面节点的配置")
    private String menuCode;

    @Schema(description = "只看未挂菜单的配置(含挂到已删除菜单的配置)")
    private Boolean unlinked;

    @Schema(description = "状态(active=启用,disabled=停用)", allowableValues = {"active", "disabled"})
    private String status;

    public String getKeyword() {
        return keyword;
    }

    public void setKeyword(String keyword) {
        this.keyword = keyword;
    }

    public String getMenuCode() {
        return menuCode;
    }

    public void setMenuCode(String menuCode) {
        this.menuCode = menuCode;
    }

    public Boolean getUnlinked() {
        return unlinked;
    }

    public void setUnlinked(Boolean unlinked) {
        this.unlinked = unlinked;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }
}
