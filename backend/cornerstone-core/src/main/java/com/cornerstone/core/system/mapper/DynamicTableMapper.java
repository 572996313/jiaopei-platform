package com.cornerstone.core.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cornerstone.core.system.domain.entity.DynamicTableEntity;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;

/**
 * 动态单表登记 Mapper。
 *
 * <p>业务数据不走 Mapper：物理表名与列名要在运行期按登记信息拼 SQL，
 * 统一由 DynamicDataServiceImpl 用 JdbcTemplate 处理。</p>
 */
public interface DynamicTableMapper extends BaseMapper<DynamicTableEntity> {

    /**
     * 登记记录物理删除：与 sys_form_config 等配置表同口径，避免墓碑占住 (table_code, deleted) 唯一键，
     * 导致同一编码删除后无法重新登记。
     */
    @Delete("DELETE FROM sys_dynamic_table WHERE id = #{id}")
    int physicalDeleteById(@Param("id") Long id);
}
