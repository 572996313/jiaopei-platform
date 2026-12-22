package com.cornerstone.core.auth.scope;

/**
 * 资源列的数据范围收窄方式。
 *
 * <p>同一张表上「校区」这一列在不同业务里的语义不同，不能只声明列名：</p>
 * <ul>
 *   <li>{@link #DIRECT}：非空归属列，受限时追加 {@code column IN (...)}；</li>
 *   <li>{@link #INCLUDING_NULL}：可空列，{@code NULL} 表示机构通用/未分配，受限用户仍可见；</li>
 *   <li>{@link #WITH_ALL_SENTINEL}：哨兵列，等于哨兵值（通常是 0）的行对所有受限用户可见。</li>
 * </ul>
 *
 * <p>没有直接归属列、需要经其他表推导的资源暂不放进通用模式，由业务侧显式守卫处理，
 * 后续再按实际需要扩展。</p>
 */
public enum DataScopeColumnMode {

    /** 非空归属列：受限时追加 {@code column IN (白名单)}。 */
    DIRECT,

    /** 可空列：{@code NULL} 表示机构通用/未分配，受限用户仍可见。 */
    INCLUDING_NULL,

    /** 哨兵列：等于哨兵值的行对所有受限用户可见（如校区日历 0=全校区）。 */
    WITH_ALL_SENTINEL
}
