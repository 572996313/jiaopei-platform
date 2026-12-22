package com.cornerstone.module.education.support;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.cornerstone.core.auth.scope.DataScopeBinding;
import com.cornerstone.core.auth.scope.DataScopeColumnMode;
import com.cornerstone.core.auth.scope.DataScopeDimensionApplier;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * 班级维度的资源列执行器：把资源声明里的列与模式翻译成 {@link ClassScopeGuard} 调用。
 *
 * <p>列语义与存量守卫保持一致：非空班级列、可空班级列、哨兵列（0=全班级通用）。
 * 只带 student_id 的表仍走 {@link ClassScopeGuard#applyStudentIds} 或
 * {@link EducationCampusScopeSupport} 显式守卫，不在此处伪装成直接列。</p>
 */
@Component("classDataScopeDimensionApplier")
public class ClassDataScopeDimensionApplier implements DataScopeDimensionApplier {

    @Override
    public String dimensionKey() {
        return ClassScopeGuard.DIMENSION_KEY;
    }

    @Override
    public <T> void apply(QueryWrapper<T> wrapper, DataScopeBinding binding) {
        switch (binding.mode()) {
            case DIRECT -> ClassScopeGuard.apply(wrapper, binding.column());
            case INCLUDING_NULL -> applyIncludingNull(wrapper, binding.column());
            case WITH_ALL_SENTINEL -> ClassScopeGuard.applyWithAllSentinel(
                wrapper, binding.column(), binding.sentinelValue());
        }
    }

    @Override
    public String toSqlCondition(String qualifiedColumn, DataScopeBinding binding) {
        Set<Long> ids = ClassScopeGuard.classIds();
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

    private <T> void applyIncludingNull(QueryWrapper<T> wrapper, String column) {
        Set<Long> ids = ClassScopeGuard.classIds();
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
