package com.cornerstone.core.tenant.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cornerstone.core.tenant.domain.InstitutionEntity;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

public interface InstitutionMapper extends BaseMapper<InstitutionEntity> {

    /**
     * 移动组织节点后批量重写下级路径与层级。
     *
     * <p>只匹配以 {@code oldPath} 开头的行并排除节点自身，因此不会误伤兄弟节点；
     * {@code org_path} 由数字与斜杠组成，CHAR_LENGTH 与字节长度一致。</p>
     */
    @Update("UPDATE sys_institution"
        + " SET org_path = CONCAT(#{newPath}, SUBSTRING(org_path, CHAR_LENGTH(#{oldPath}) + 1)),"
        + "     org_level = org_level + #{levelDelta}"
        + " WHERE deleted = 0"
        + "   AND id <> #{id}"
        + "   AND org_path LIKE CONCAT(#{oldPath}, '%')")
    int moveDescendants(@Param("id") Long id,
                        @Param("oldPath") String oldPath,
                        @Param("newPath") String newPath,
                        @Param("levelDelta") int levelDelta);

    /**
     * 物理删除组织节点。
     *
     * <p>{@code sys_institution} 的 org_code、org_name 唯一键都带 deleted 列，只容得下一条
     * 墓碑；走逻辑删除会让同一编码/名称无法再次创建。删除入口已先挡掉所有引用，删除时
     * 外键面为空，物理删除不会触发 1451。</p>
     */
    @Delete("DELETE FROM sys_institution WHERE id = #{id}")
    int physicalDeleteById(@Param("id") Long id);
}
