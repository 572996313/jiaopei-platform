package com.cornerstone.core.tenant.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.common.model.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 部门。部门树按机构隔离：一个部门只属于一个机构，下级部门不能跨机构。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_department")
public class DepartmentEntity extends BaseEntity {

    private Long institutionId;
    /** 上级部门ID；null = 顶级部门 */
    private Long parentId;
    /** 部门物化路径，形如 /1/12/；子树查询按前缀匹配 */
    private String deptPath;
    /** 部门层级，顶级 = 1 */
    private Integer deptLevel;
    private String deptCode;
    private String deptName;
    /** 负责人用户ID，可空 */
    private Long leaderUserId;
    private Integer sortNo;
    /** active 启用 / disabled 停用 */
    private String status;
    private String remark;
}
