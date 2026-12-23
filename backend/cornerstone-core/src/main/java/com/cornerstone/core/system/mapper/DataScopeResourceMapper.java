package com.cornerstone.core.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cornerstone.core.system.domain.entity.DataScopeResourceEntity;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;

/**
 * 数据范围资源配置 Mapper。
 *
 * <p>配置表与动态表登记同口径物理删除，避免墓碑占住唯一键。</p>
 */
public interface DataScopeResourceMapper extends BaseMapper<DataScopeResourceEntity> {

    @Delete("DELETE FROM sys_data_scope_resource WHERE id = #{id}")
    int physicalDeleteById(@Param("id") Long id);
}
