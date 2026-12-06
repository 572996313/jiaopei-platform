package com.cornerstone.core.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cornerstone.core.auth.domain.RoleDataScopeSchemeDimEntity;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;

public interface RoleDataScopeSchemeDimMapper extends BaseMapper<RoleDataScopeSchemeDimEntity> {

    /** 保存方案时整组替换该方案包含的维度。 */
    @Delete("DELETE FROM sys_role_data_scope_scheme_dim WHERE scheme_id = #{schemeId}")
    int physicalDeleteBySchemeId(@Param("schemeId") Long schemeId);
}
