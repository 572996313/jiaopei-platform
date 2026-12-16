package com.cornerstone.core.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cornerstone.core.system.domain.entity.WorkbenchCardEntity;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;

public interface WorkbenchCardMapper extends BaseMapper<WorkbenchCardEntity> {

    /** 工作台卡片随工作台聚合保存：更新时物理删除旧卡片再插新卡片 */
    @Delete("DELETE FROM sys_workbench_card WHERE workbench_id = #{workbenchId}")
    int physicalDeleteByWorkbenchId(@Param("workbenchId") Long workbenchId);
}
