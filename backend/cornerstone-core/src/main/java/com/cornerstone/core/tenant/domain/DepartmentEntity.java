package com.cornerstone.core.tenant.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.common.model.BaseEntity;
import com.cornerstone.core.common.model.QueryField;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 部门。部门树按机构隔离：一个部门只属于一个机构，下级部门不能跨机构。
 *
 * <p>通用列表（system-departments）按整表开放取数：编码/名称参与关键字模糊搜索，
 * 组树与守卫专用列显式排除，其余持久化列默认可查可排。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_department")
public class DepartmentEntity extends BaseEntity {

    private Long institutionId;
    /** 上级部门ID；null = 顶级部门。组树字段，不开放为查询/排序列 */
    @QueryField(ignore = true)
    private Long parentId;
    /** 部门物化路径，形如 /1/12/；子树查询按前缀匹配（守卫专用列，不开放给客户端） */
    @QueryField(ignore = true)
    private String deptPath;
    /** 部门层级，顶级 = 1 */
    private Integer deptLevel;
    /** 编码参与关键字模糊搜索 */
    @QueryField(keyword = true)
    private String deptCode;
    /** 名称参与关键字模糊搜索 */
    @QueryField(keyword = true)
    private String deptName;
    /** 负责人用户ID，可空。列表列经 department-leaders 数据源映射展示名 */
    private Long leaderUserId;
    private Integer sortNo;
    /** active 启用 / disabled 停用 */
    private String status;
    private String remark;
}
