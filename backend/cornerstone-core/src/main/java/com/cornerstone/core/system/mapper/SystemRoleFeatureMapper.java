package com.cornerstone.core.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cornerstone.core.system.domain.SystemRoleFeatureEntity;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;

public interface SystemRoleFeatureMapper extends BaseMapper<SystemRoleFeatureEntity> {

    @Delete("DELETE FROM sys_role_feature WHERE role_id = #{roleId}")
    int physicalDeleteByRoleId(@Param("roleId") Long roleId);

    @Delete("DELETE FROM sys_role_feature WHERE feature_id = #{featureId}")
    int physicalDeleteByFeatureId(@Param("featureId") Long featureId);
}