package com.cornerstone.module.education.support;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.auth.domain.RoleDataScopeEntity;
import com.cornerstone.core.auth.mapper.RoleDataScopeMapper;
import com.cornerstone.core.auth.scope.DataScopeContext;
import com.cornerstone.core.auth.scope.DataScopeLevel;
import com.cornerstone.core.auth.scope.ResolvedDataScope;
import com.cornerstone.core.auth.scope.RoleDataScopeResolver;
import com.cornerstone.core.auth.scope.RoleDataScopeRowLoader;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * 班级维度的登录快照解析。
 *
 * <p>这里<b>故意不走上层机构继承</b>：班级 ID 属于配置机构自己的 {@code jp_class}，
 * 把集团配的白名单继承给分公司后，分公司按自己的班级表求交会得到空集，管理员却看不出原因。
 * 所以只读取「配置机构 = 登录机构」的授权行；上级机构的班级白名单不向下传递，
 * 分公司需要在自己的角色授权里重新指定班级。</p>
 *
 * <p>上级机构确实对某个角色配了班级范围（非「全部」），但当前机构还没配时，
 * 按「自定义空集」处理 —— 宁可看不到任何班级，也不能因为白名单没继承就退化成「不限制」。
 * 只有当前机构完全没配过、上级也没配过时，才沿用框架口径「未配置 = 不限制」。</p>
 *
 * <p>多角色合并仍复用 {@link RoleDataScopeRowLoader#combine} 的并集口径
 * （任一参与角色未配置 = 该维度不限制）。</p>
 */
@Component("classRoleDataScopeResolver")
public class ClassRoleDataScopeResolver implements RoleDataScopeResolver {

    private final RoleDataScopeMapper roleDataScopeMapper;

    public ClassRoleDataScopeResolver(RoleDataScopeMapper roleDataScopeMapper) {
        this.roleDataScopeMapper = roleDataScopeMapper;
    }

    @Override
    public String dimensionKey() {
        return ClassScopeGuard.DIMENSION_KEY;
    }

    @Override
    public ResolvedDataScope resolve(DataScopeContext context) {
        if (context == null || context.institutionId() == null
            || context.roleIds() == null || context.roleIds().isEmpty()) {
            return null;
        }
        List<Long> roleIds = context.roleIds().stream().filter(java.util.Objects::nonNull).distinct().toList();
        if (roleIds.isEmpty()) {
            return null;
        }
        List<RoleDataScopeEntity> rows = roleDataScopeMapper.selectList(
                new LambdaQueryWrapper<RoleDataScopeEntity>()
                    .eq(RoleDataScopeEntity::getScopeType, dimensionKey())
                    .in(RoleDataScopeEntity::getRoleId, roleIds))
            .stream()
            .filter(row -> dimensionKey().equals(row.getScopeType()))
            .toList();
        Map<Long, List<RoleDataScopeEntity>> rowsByRole = new LinkedHashMap<>();
        for (Long roleId : roleIds) {
            List<RoleDataScopeEntity> roleRows = rows.stream()
                .filter(row -> roleId.equals(row.getRoleId()))
                .toList();
            List<RoleDataScopeEntity> ownRows = roleRows.stream()
                .filter(row -> java.util.Objects.equals(row.getInstitutionId(), context.institutionId()))
                .toList();
            if (!ownRows.isEmpty()) {
                rowsByRole.put(roleId, ownRows);
                continue;
            }
            boolean foreignRestricting = roleRows.stream()
                .anyMatch(row -> !DataScopeLevel.ALL.equals(row.getScopeLevel()));
            if (foreignRestricting) {
                // 上级配过范围但当前机构没配：不继承白名单，同时按空集拒绝，避免变成不限制
                RoleDataScopeEntity denyAll = new RoleDataScopeEntity();
                denyAll.setRoleId(roleId);
                denyAll.setInstitutionId(context.institutionId());
                denyAll.setScopeType(dimensionKey());
                denyAll.setScopeValue(0L);
                denyAll.setScopeLevel(DataScopeLevel.CUSTOM);
                rowsByRole.put(roleId, List.of(denyAll));
            }
        }
        return RoleDataScopeRowLoader.combine(dimensionKey(), rowsByRole, roleIds);
    }
}
