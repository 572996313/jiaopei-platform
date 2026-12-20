package com.cornerstone.core.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cornerstone.core.system.domain.SystemJobTemplateEntity;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;

public interface SystemJobTemplateMapper extends BaseMapper<SystemJobTemplateEntity> {

    /** 模板是可重建的配置数据，删除走物理删除，彻底腾出 (template_code, deleted) 唯一键位。 */
    @Delete("DELETE FROM sys_job_template WHERE id = #{id}")
    int physicalDeleteById(@Param("id") Long id);
}
