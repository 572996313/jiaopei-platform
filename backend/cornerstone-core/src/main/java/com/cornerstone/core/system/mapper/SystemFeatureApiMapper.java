package com.cornerstone.core.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cornerstone.core.system.domain.SystemFeatureApiEntity;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;

public interface SystemFeatureApiMapper extends BaseMapper<SystemFeatureApiEntity> {

    @Delete("DELETE FROM sys_feature_api WHERE feature_id = #{featureId}")
    int physicalDeleteByFeatureId(@Param("featureId") Long featureId);
}