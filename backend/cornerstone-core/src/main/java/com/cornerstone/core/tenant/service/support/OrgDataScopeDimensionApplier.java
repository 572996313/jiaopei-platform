package com.cornerstone.core.tenant.service.support;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.cornerstone.core.auth.scope.DataScopeBinding;
import com.cornerstone.core.auth.scope.DataScopeColumnMode;
import com.cornerstone.core.auth.scope.DataScopeDimensionApplier;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * 组织维度的资源列执行器。
 *
 * <p>组织维度恒收窄到「本机构 / 本机构及下级 / 自定义白名单」，
 * 只支持非空归属列；可空列和哨兵列的组织语义需要单独设计，暂不开放。</p>
 */
@Component("orgDataScopeDimensionApplier")
public class OrgDataScopeDimensionApplier implements DataScopeDimensionApplier {

    @Override
    public String dimensionKey() {
        return OrgScopeGuard.DIMENSION_KEY;
    }

    @Override
    public List<DataScopeColumnMode> supportedModes() {
        return List.of(DataScopeColumnMode.DIRECT);
    }

    @Override
    public <T> void apply(QueryWrapper<T> wrapper, DataScopeBinding binding) {
        if (binding.mode() != DataScopeColumnMode.DIRECT) {
            throw new IllegalStateException("组织维度只支持非空归属列：" + binding.column());
        }
        OrgScopeGuard.apply(wrapper, binding.column());
    }

    @Override
    public String toSqlCondition(String qualifiedColumn, DataScopeBinding binding) {
        if (binding.mode() != DataScopeColumnMode.DIRECT) {
            throw new IllegalStateException("组织维度只支持非空归属列：" + binding.column());
        }
        return OrgScopeGuard.conditionSql(qualifiedColumn);
    }
}
