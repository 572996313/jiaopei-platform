package com.cornerstone.core.tenant.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cornerstone.core.tenant.domain.DepartmentEntity;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Delete;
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
     * 批量取本机构部门负责人的展示名，供部门树一次填好 leaderName，免去前端按 id 反查用户。
     *
     * <p>只查挂在负责人位上的账号（IN 子查询），与 {@link #countUserInInstitution} 同口径：
     * {@code deleted = 0} 且属于同一机构。displayName 为空时退回 username；两者都空的行
     * 由调用方兜底成「用户 #{id}」。</p>
     */
    @Select("SELECT u.id AS userId,"
        + "       COALESCE(NULLIF(u.display_name, ''), u.username) AS displayName"
        + "  FROM sys_user_account u"
        + " WHERE u.deleted = 0"
        + "   AND u.institution_id = #{institutionId}"
        + "   AND u.id IN (SELECT d.leader_user_id FROM sys_department d"
        + "                 WHERE d.deleted = 0"
        + "                   AND d.institution_id = #{institutionId}"
        + "                   AND d.leader_user_id IS NOT NULL)")
    List<Map<String, Object>> selectLeaderNames(@Param("institutionId") Long institutionId);

    /**
     * 全机构负责人的展示名清单（不分机构）。供负责人选项接口在「平台管理员 + 未指定机构」
     * 时使用：选项是 ID→名字 的映射清单，要覆盖管理员可见的全部机构行，
     * 否则其它机构的负责人在列表里只能显示裸 ID。非管理员不走本查询，仍按登录机构收窄。
     */
    @Select("SELECT u.id AS userId,"
        + "       COALESCE(NULLIF(u.display_name, ''), u.username) AS displayName"
        + "  FROM sys_user_account u"
        + " WHERE u.deleted = 0"
        + "   AND u.id IN (SELECT d.leader_user_id FROM sys_department d"
        + "                 WHERE d.deleted = 0"
        + "                   AND d.leader_user_id IS NOT NULL)")
    List<Map<String, Object>> selectAllLeaderNames();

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

    /**
     * 物理删除部门。
     *
     * <p>{@code uk_sys_department_code(institution_id, dept_code, deleted)} 只容得下一条墓碑：
     * 走逻辑删除后，同一部门编码会既查不到又建不回来；而且本表挂了指向 sys_institution 的
     * 外键，墓碑会一直被组织删除的引用统计挡住，让父组织永远删不掉。删除入口已先挡掉下级
     * 部门与在编用户，删除时外键面为空，物理删除不会触发 1451。</p>
     */
    @Delete("DELETE FROM sys_department WHERE id = #{id}")
    int physicalDeleteById(@Param("id") Long id);
}
