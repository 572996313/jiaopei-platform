package com.cornerstone.core.auth.scope;

/**
 * 数据范围动态档位的请求期展开器（底座 SPI）。
 *
 * <p>像「本人任教班级」这类以登录用户的业务关联关系为锚点的档位，登录时只把档位写进
 * Redis 会话快照（不存具体节点），每次请求重建登录主体时由本接口按当前库里的关系现算节点集合。
 * 这样老师换班、加助教/代课后立即生效，不需要退出重登，也不用为此失效整批会话。</p>
 *
 * <p>实现由业务模块提供；core 不感知任何业务关系。展开结果为空集时按「受限且无可见节点」
 * 处理（失败方向收紧），不能返回 {@code null} 或退化成不限制。</p>
 */
public interface RoleDataScopeAssignmentExpander {

    /** 维度标识，与 {@link RoleDataScopeResolver#dimensionKey()} 一致。 */
    String dimensionKey();

    /**
     * 展开一个维度的范围赋值。
     *
     * @param context    当前登录用户上下文（用户、机构、部门）
     * @param assignment 登录快照里的赋值；不需要展开的档位原样返回
     * @return 展开后的赋值；通常把动态档折算成 {@link DataScopeLevel#CUSTOM} + 节点集合
     */
    DataScopeAssignment expand(DataScopeContext context, DataScopeAssignment assignment);
}
