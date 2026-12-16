package com.cornerstone.core.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cornerstone.core.system.domain.SystemFeatureEntity;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;

public interface SystemFeatureMapper extends BaseMapper<SystemFeatureEntity> {

    @Delete("DELETE FROM sys_feature WHERE id = #{id}")
    int physicalDeleteById(@Param("id") Long id);
}