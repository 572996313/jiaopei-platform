package com.cornerstone.core.system.mapper;

import com.cornerstone.core.system.domain.entity.UpgradeMigrationArchiveEntity;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 迁移档案 Mapper：通用列表引擎按实体通道自动注册 {@code sys_upgrade_migration_archive}
 * 的查询能力（QueryDefinition.open），这里只补扫描器需要的两条自定义 SQL。
 *
 * <p>按 (track, version) 查与物理删都要绕开 {@code @TableLogic}：upsert 需要读到软删行
 * 以便复活，幽灵行必须物理删除——软删会让同键重插撞唯一索引
 * {@code uk_upgrade_archive_track_version}（实体类注释有完整口径）。</p>
 */
public interface UpgradeMigrationArchiveMapper
    extends com.baomidou.mybatisplus.core.mapper.BaseMapper<UpgradeMigrationArchiveEntity> {

    /** 按 (track, version) 查唯一行，**含软删行**——upsert 幂等的判定查询。 */
    @Select("SELECT * FROM sys_upgrade_migration_archive "
        + "WHERE track = #{track} AND version = #{version} LIMIT 1")
    UpgradeMigrationArchiveEntity selectByKeyIncludingDeleted(
        @Param("track") String track, @Param("version") Integer version);

    /** 按 (track, version) 物理删除（含软删行）——幽灵行清理与本表重扫归零用。 */
    @Delete("DELETE FROM sys_upgrade_migration_archive "
        + "WHERE track = #{track} AND version = #{version}")
    int deleteByKeyPhysically(@Param("track") String track, @Param("version") Integer version);
}
