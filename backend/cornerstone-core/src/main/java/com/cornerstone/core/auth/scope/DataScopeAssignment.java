package com.cornerstone.core.auth.scope;

import java.util.Set;

/**
 * 登录快照里的一个维度范围。
 *
 * <p>只有「受限」的维度才会写进快照；不限制的维度直接缺席。可见集合口径恒为
 * <b>锚点(档位) ∪ values</b>：锚点由 {@link DataScopeLevel} 决定（本人机构 / 本人部门 /
 * 本人账号），查询时按物化路径展开；{@code values} 是多角色自定义白名单的并集，
 * 档位比自定义更宽时仍然叠加，这样多角色取并集才成立。</p>
 *
 * @param level  数据范围档位，取值见 {@link DataScopeLevel}
 * @param values 自定义白名单并集；纯锚点档位为空集
 */
public record DataScopeAssignment(String level, Set<Long> values) {

    public DataScopeAssignment {
        values = values == null ? Set.of() : Set.copyOf(values);
    }
}
