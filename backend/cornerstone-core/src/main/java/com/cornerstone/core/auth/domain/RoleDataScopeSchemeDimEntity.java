package com.cornerstone.core.auth.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.common.model.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 数据范围方案包含的一个维度。维度标识必须来自已注册的 {@code RoleDataScopeDimension}，
 * 保存时由服务层校验，页面不能凭空新增。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_role_data_scope_scheme_dim")
public class RoleDataScopeSchemeDimEntity extends BaseEntity {

    private Long schemeId;
    private String dimensionKey;
    private Integer sortOrder;
}
