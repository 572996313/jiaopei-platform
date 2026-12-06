package com.cornerstone.core.auth.scope;

import java.util.Set;

/**
 * 登录快照里的一段数据范围。
 *
 * @param dimensionKey 维度标识，如 CAMPUS
 * @param level        档位，见 {@link DataScopeLevel}
 * @param restricted   false=不限制；true=按档位收窄
 * @param values       自定义白名单并集，与档位锚点叠加；纯锚点档位为空集。
 *                     {@code restricted=true} 且档位为 CUSTOM、白名单为空集表示
 *                     没有任何可见节点（拒绝而非放开）
 */
public record ResolvedDataScope(String dimensionKey, String level, boolean restricted, Set<Long> values) {

    /** 兼容只区分「全部/指定」的旧维度：指定即自定义白名单。 */
    public ResolvedDataScope(String dimensionKey, boolean restricted, Set<Long> values) {
        this(dimensionKey, restricted ? DataScopeLevel.CUSTOM : DataScopeLevel.ALL, restricted, values);
    }
}
