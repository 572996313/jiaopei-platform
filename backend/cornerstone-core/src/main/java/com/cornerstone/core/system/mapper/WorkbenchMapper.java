package com.cornerstone.core.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cornerstone.core.system.domain.entity.WorkbenchEntity;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;

public interface WorkbenchMapper extends BaseMapper<WorkbenchEntity> {

    /** 物理删除:工作台删除时连同卡片/角色绑定行一起清掉 */
    @Delete("DELETE FROM sys_workbench WHERE id = #{id}")
    int physicalDeleteById(@Param("id") Long id);
}
