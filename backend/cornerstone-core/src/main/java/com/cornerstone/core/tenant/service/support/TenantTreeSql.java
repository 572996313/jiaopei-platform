package com.cornerstone.core.tenant.service.support;

/**
 * 组织树 / 部门树的子树查询片段。
 *
 * <p>数据范围档位（企业及以下级、部门及以下级）在查询时按物化路径展开，而不是把路径写进
 * 登录快照——组织或部门被移动后路径会变，快照里的旧路径要么失效（少看数据），要么更糟
 * （前缀恰好还匹配到别的子树）。用子查询取「当前路径」可以保证调岗、移部门后立即生效。</p>
 *
 * <p>只拼接服务端会话里的雪花 ID（{@code Long}），不接受客户端输入，不存在注入面。
 * {@code NULLIF(..., '')} 是必要的兜底：历史行的路径可能为空串，若不处理，
 * {@code CONCAT('', '%')} 会退化成 {@code '%'}，把整棵树都放出来；改成 NULL 后
 * {@code LIKE NULL} 恒不成立，失败方向是收紧而不是放开。</p>
 */
public final class TenantTreeSql {

    private TenantTreeSql() {
    }

    /** 某机构及其下级机构的 id 集合（含自身）。 */
    public static String institutionSubtreeSql(Long rootInstitutionId) {
        return "SELECT id FROM sys_institution WHERE deleted = 0 AND org_path LIKE CONCAT("
            + "NULLIF((SELECT org_path FROM sys_institution WHERE id = " + rootInstitutionId + "), ''), '%')";
    }

    /** 某部门及其下级部门的 id 集合（含自身）。 */
    public static String departmentSubtreeSql(Long rootDepartmentId) {
        return "SELECT id FROM sys_department WHERE deleted = 0 AND dept_path LIKE CONCAT("
            + "NULLIF((SELECT dept_path FROM sys_department WHERE id = " + rootDepartmentId + "), ''), '%')";
    }
}
