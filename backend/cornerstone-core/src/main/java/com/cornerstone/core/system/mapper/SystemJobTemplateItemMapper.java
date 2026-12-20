package com.cornerstone.core.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cornerstone.core.system.domain.SystemJobTemplateItemEntity;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;

public interface SystemJobTemplateItemMapper extends BaseMapper<SystemJobTemplateItemEntity> {

    @Delete("DELETE FROM sys_job_template_item WHERE template_id = #{templateId}")
    int physicalDeleteByTemplateId(@Param("templateId") Long templateId);
}
