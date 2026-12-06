package com.cornerstone.core.tenant.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cornerstone.core.tenant.domain.DepartmentEntity;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

public interface DepartmentMapper extends BaseMapper<DepartmentEntity> {

    /** 删除部门前的占用检查：是否有用户挂在这个部门下。 */
    @Select("SELECT COUNT(*) FROM sys_user_account WHERE deleted = 0 AND department_id = #{departmentId}")
    long countUsersByDepartment(@Param("departmentId") Long departmentId);

    /** 负责人校验：该用户必须存在且属于同一机构，避免把别家账号设成本机构部门负责人。 */
    @Select("SELECT COUNT(*) FROM sys_user_account"
        + " WHERE deleted = 0 AND id = #{userId} AND institution_id = #{institutionId}")
    long countUserInInstitution(@Param("userId") Long userId,
                                @Param("institutionId") Long institutionId);

    /**
     * 移动部门后批量重写下级路径与层级；只匹配同一机构、以 {@code oldPath} 开头的行并排除自身。
     */
    @Update("UPDATE sys_department"
        + " SET dept_path = CONCAT(#{newPath}, SUBSTRING(dept_path, CHAR_LENGTH(#{oldPath}) + 1)),"
        + "     dept_level = dept_level + #{levelDelta}"
        + " WHERE deleted = 0"
        + "   AND institution_id = #{institutionId}"
        + "   AND id <> #{id}"
        + "   AND dept_path LIKE CONCAT(#{oldPath}, '%')")
    int moveDescendants(@Param("institutionId") Long institutionId,
                        @Param("id") Long id,
                        @Param("oldPath") String oldPath,
                        @Param("newPath") String newPath,
                        @Param("levelDelta") int levelDelta);
}
