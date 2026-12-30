package com.cornerstone.core.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cornerstone.core.system.domain.entity.UpgradeSeedTableEntity;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;

/**
 * 升级治理 Mapper：UpgradeSeedTableEntity 的通用 CRUD。
 *
 * <p>删除走物理删除：种子表清单「删了再建同名」属正常工作流，逻辑删除的墓碑会在
 * 第二次删同名表时撞唯一键 {@code uk_upgrade_seed_table_name}（AGENTS 逻辑删除唯一键收口）。</p>
 */
public interface UpgradeSeedTableMapper extends BaseMapper<UpgradeSeedTableEntity> {

    /** 按主键物理删除（含软删行）。 */
    @Delete("DELETE FROM sys_upgrade_seed_table WHERE id = #{id}")
    int physicalDeleteById(@Param("id") Long id);
}
