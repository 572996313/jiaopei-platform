package com.cornerstone.core.system.dto;

import com.cornerstone.core.common.model.PageQuery;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 菜单分页查询参数,GET /api/system/menus/page 使用。
 */
@Schema(description = "菜单分页查询参数")
public class MenuPageQuery extends PageQuery {

    /**
     * 左树选中节点的 id。目录节点会展开成它自己及其下所有后代节点,
     * 页面节点只匹配自己;id 不存在(菜单已删除)时返回空页。
     */
    @Schema(description = "左树选中的节点 id;目录节点包含其下所有后代节点,页面节点只匹配自身")
    private Long menuId;

    public Long getMenuId() {
        return menuId;
    }

    public void setMenuId(Long menuId) {
        this.menuId = menuId;
    }
}
