package com.cornerstone.module.education.support;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.cornerstone.core.system.insight.DataScopeInsight;
import java.util.Set;

/**
 * 权限解释器行数计数器共用的查询收窄：与对应守卫的 SQL 语义一一对应。
 *
 * <p>计数口径 = 各页面主查询的真实守卫口径，改守卫时同步改这里，
 * 否则解释器给出的「预计可见行数」会与实际不符。</p>
 */
final class InsightScopeWrappers {

    private InsightScopeWrappers() {
    }

    /** 机构收窄：等价于业务侧的 InstitutionScopeGuard（平台管理员不追加）。 */
    static <T> void applyInstitution(LambdaQueryWrapper<T> wrapper,
                                     SFunction<T, Long> column,
                                     DataScopeInsight insight) {
        if (!insight.platformAdmin()) {
            wrapper.eq(column, insight.institutionId());
        }
    }

    /** 等价于 CampusScopeGuard.apply / ClassScopeGuard.apply：null=不限制，空集=全部拒绝。 */
    static <T> void applyWhitelist(LambdaQueryWrapper<T> wrapper,
                                   SFunction<T, Long> column,
                                   Set<Long> ids) {
        if (ids == null) {
            return;
        }
        if (ids.isEmpty()) {
            wrapper.apply("1 = 0");
            return;
        }
        wrapper.in(column, ids);
    }

    /** 等价于 CampusScopeGuard.applyIncludingNull：NULL 视为机构通用，受限角色仍可见。 */
    static <T> void applyWhitelistIncludingNull(LambdaQueryWrapper<T> wrapper,
                                                SFunction<T, Long> column,
                                                Set<Long> ids) {
        if (ids == null) {
            return;
        }
        if (ids.isEmpty()) {
            wrapper.apply("1 = 0");
            return;
        }
        wrapper.and(w -> w.isNull(column).or().in(column, ids));
    }
}
