package com.cornerstone.core.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cornerstone.core.system.domain.entity.DataScopeResourceBindingEntity;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;

/**
 * 数据范围资源维度绑定 Mapper。
 */
public interface DataScopeResourceBindingMapper extends BaseMapper<DataScopeResourceBindingEntity> {

    /** 保存配置前整体清掉旧绑定（物理删除）。 */
    @Delete("DELETE FROM sys_data_scope_resource_binding WHERE resource_id = #{resourceId}")
    int physicalDeleteByResourceId(@Param("resourceId") Long resourceId);
}
