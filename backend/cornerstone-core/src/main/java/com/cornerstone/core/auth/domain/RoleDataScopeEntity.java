package com.cornerstone.core.auth.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.common.model.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 角色数据范围授权。一条记录 = 某角色在某机构的某维度里包含某个节点。
 *
 * <p>未配置任何记录表示该维度不限制；{@code scopeLevel} 记录档位（企业级/部门级/自定义等），
 * 只有自定义档才会把所选节点写进 {@code scopeValue}，其余档位落一行哨兵 0，由登录用户
 * 的机构/部门/账号位置在查询时推导。具体节点是否合法由各业务模块的
 * {@code RoleDataScopeDimension} 校验，底座只负责存储与登录快照解析。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_role_data_scope")
public class RoleDataScopeEntity extends BaseEntity {

    private Long roleId;
    private Long institutionId;
    private String scopeType;
    private Long scopeValue;
    /** 数据范围档位，取值见 {@code DataScopeLevel}；自定义档以外的行固定为 0 值哨兵 */
    private String scopeLevel;
}
