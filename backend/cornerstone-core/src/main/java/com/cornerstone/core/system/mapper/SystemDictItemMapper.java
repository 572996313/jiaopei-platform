package com.cornerstone.core.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cornerstone.core.system.domain.SystemDictItemEntity;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface SystemDictItemMapper extends BaseMapper<SystemDictItemEntity> {

    /**
     * 物理删除:唯一键含 deleted 列,软删墓碑(deleted=1)会让同键"删除→重建→再删"的
     * 第二次删除撞唯一键(每键仅容一条墓碑)。删除动作的审计由操作日志承担。
     */
    @Delete("DELETE FROM sys_dict_item WHERE id = #{id}")
    int physicalDeleteById(@Param("id") Long id);

    /**
     * 按类型统计条目数,供字典类型列表一次带回徽标;显式排除逻辑删除行。
     * 返回列:type_id、item_count。
     */
    @Select("SELECT type_id, COUNT(*) AS item_count FROM sys_dict_item WHERE deleted = 0 GROUP BY type_id")
    List<Map<String, Object>> countItemsByType();
}
