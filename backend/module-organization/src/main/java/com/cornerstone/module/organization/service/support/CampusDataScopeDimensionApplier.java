package com.cornerstone.module.organization.service.support;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.cornerstone.core.auth.scope.DataScopeBinding;
import com.cornerstone.core.auth.scope.DataScopeColumnMode;
import com.cornerstone.core.auth.scope.DataScopeDimensionApplier;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * 校区维度的资源列执行器：把资源声明里的列与模式翻译成 {@link CampusScopeGuard} 调用。
 *
 * <p>列语义与存量守卫保持一致：非空列、可空列（NULL=机构通用）、哨兵列（0=全校区）。
 * 无校区列、只能经班级推导的表仍走 {@code applyClassIds} 显式守卫，不在此处伪装成直接列。</p>
 */
@Component("campusDataScopeDimensionApplier")
public class CampusDataScopeDimensionApplier implements DataScopeDimensionApplier {

    @Override
    public String dimensionKey() {
        return CampusScopeGuard.DIMENSION_KEY;
    }

    @Override
    public <T> void apply(QueryWrapper<T> wrapper, DataScopeBinding binding) {
        switch (binding.mode()) {
            case DIRECT -> CampusScopeGuard.apply(wrapper, binding.column());
            case INCLUDING_NULL -> CampusScopeGuard.applyIncludingNull(wrapper, binding.column());
            case WITH_ALL_SENTINEL -> CampusScopeGuard.applyWithAllSentinel(
                wrapper, binding.column(), binding.sentinelValue());
        }
    }

    @Override
    public String toSqlCondition(String qualifiedColumn, DataScopeBinding binding) {
        Set<Long> ids = CampusScopeGuard.campusIds();
        if (ids == null) {
            return null;
        }
        if (ids.isEmpty()) {
            return "1 = 0";
        }
        String idList = ids.stream().sorted().map(String::valueOf).collect(Collectors.joining(","));
        return switch (binding.mode()) {
            case DIRECT -> qualifiedColumn + " IN (" + idList + ")";
            case INCLUDING_NULL -> "(" + qualifiedColumn + " IS NULL OR "
                + qualifiedColumn + " IN (" + idList + "))";
            case WITH_ALL_SENTINEL -> "(" + qualifiedColumn + " = " + binding.sentinelValue()
                + " OR " + qualifiedColumn + " IN (" + idList + "))";
        };
    }
}
