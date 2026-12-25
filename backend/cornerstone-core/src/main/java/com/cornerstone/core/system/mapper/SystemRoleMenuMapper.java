package com.cornerstone.core.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cornerstone.core.system.domain.SystemRoleMenuEntity;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;

public interface SystemRoleMenuMapper extends BaseMapper<SystemRoleMenuEntity> {

    @Delete("DELETE FROM sys_role_menu WHERE role_id = #{roleId}")
    int physicalDeleteByRoleId(@Param("roleId") Long roleId);

    /** 按钮节点退役清理：先删授权关系再删节点（sys_role_menu 对 sys_menu 有外键）。 */
    @Delete("DELETE FROM sys_role_menu WHERE menu_id = #{menuId}")
    int physicalDeleteByMenuId(@Param("menuId") Long menuId);
}
