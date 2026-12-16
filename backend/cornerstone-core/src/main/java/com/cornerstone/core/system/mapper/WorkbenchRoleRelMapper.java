package com.cornerstone.core.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cornerstone.core.system.domain.entity.WorkbenchRoleRelEntity;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;

public interface WorkbenchRoleRelMapper extends BaseMapper<WorkbenchRoleRelEntity> {

    /** 工作台角色绑定随工作台聚合保存：更新时物理删除旧绑定再插新绑定 */
    @Delete("DELETE FROM sys_workbench_role_rel WHERE workbench_id = #{workbenchId}")
    int physicalDeleteByWorkbenchId(@Param("workbenchId") Long workbenchId);
}
