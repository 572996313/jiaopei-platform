package com.cornerstone.core.auth.scope;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.auth.domain.RoleDataScopeEntity;
import com.cornerstone.core.auth.mapper.RoleDataScopeMapper;
import com.cornerstone.core.tenant.domain.InstitutionEntity;
import com.cornerstone.core.tenant.mapper.InstitutionMapper;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * 读取角色授权行并按角色合并档位，供各维度的解析器共用。
 *
 * <p>授权行按「角色 + 机构」存储，但角色是全局的、通常由上级组织（集团/企业）的管理员创建并配置。
 * 所以读取时沿 {@code sys_institution.org_path} 取祖先链，再<b>按角色取最近的机构</b>：
 * 下级机构自己配置过就用它（覆盖上级），没配置就继承上级的配置，都没有才算未配置。
 * 早期实现只按登录机构等值查询，导致「集团把角色设成部门级，分公司用户仍然看全部」。</p>
 *
 * <p>锚点档位（企业及以下级 / 部门级 / 部门及以下级 / 个人级）在查询时以登录用户为锚点展开，
 * 继承后语义仍然正确：分公司的用户落在分公司自己的部门里，不会被集团配置挪到集团部门。</p>
 */
@Component
public class RoleDataScopeRowLoader {

    /** 防御性上限：正常组织树不会这么深，脏数据（路径被写坏）时避免一次查询塞进过多机构 */
    private static final int MAX_ANCESTOR_DEPTH = 32;

    private final RoleDataScopeMapper roleDataScopeMapper;
    private final InstitutionMapper institutionMapper;

    public RoleDataScopeRowLoader(RoleDataScopeMapper roleDataScopeMapper,
                                  InstitutionMapper institutionMapper) {
        this.roleDataScopeMapper = roleDataScopeMapper;
        this.institutionMapper = institutionMapper;
    }

    /**
     * 按角色返回该维度下的授权行（已按「最近机构优先」筛选）。
     *
     * @return roleId → 该角色生效的授权行；未出现在 map 里的角色 = 未配置
     */
    public Map<Long, List<RoleDataScopeEntity>> loadByRole(Long institutionId, Collection<Long> roleIds,
                                                          String dimensionKey) {
        Map<Long, List<RoleDataScopeEntity>> result = new LinkedHashMap<>();
        if (institutionId == null || roleIds == null || roleIds.isEmpty()) {
            return result;
        }
        List<Long> distinctRoleIds = roleIds.stream().filter(Objects::nonNull).distinct().toList();
        if (distinctRoleIds.isEmpty()) {
            return result;
        }
        List<Long> chain = ancestorChain(institutionId);
        List<RoleDataScopeEntity> rows = roleDataScopeMapper.selectList(
            new LambdaQueryWrapper<RoleDataScopeEntity>()
                .in(RoleDataScopeEntity::getInstitutionId, chain)
                .eq(RoleDataScopeEntity::getScopeType, dimensionKey)
                .in(RoleDataScopeEntity::getRoleId, distinctRoleIds));

        // 祖先链下标即深度：下标越大离登录机构越近
        Map<Long, Integer> depthByInstitution = new HashMap<>();
        for (int index = 0; index < chain.size(); index++) {
            depthByInstitution.put(chain.get(index), index);
        }
        Map<Long, Integer> depthByRole = new HashMap<>();
        for (RoleDataScopeEntity row : rows) {
            Integer depth = depthByInstitution.get(row.getInstitutionId());
            if (depth == null) {
                continue;
            }
            Integer current = depthByRole.get(row.getRoleId());
            if (current == null || depth > current) {
                depthByRole.put(row.getRoleId(), depth);
                result.put(row.getRoleId(), new ArrayList<>());
            }
            if (depth.equals(depthByRole.get(row.getRoleId()))) {
                result.get(row.getRoleId()).add(row);
            }
        }
        return result;
    }

    /** 便捷方法：直接给出合并后的维度范围；null = 不限制。 */
    public ResolvedDataScope resolve(Long institutionId, Collection<Long> roleIds, String dimensionKey) {
        if (roleIds == null || roleIds.isEmpty()) {
            return null;
        }
        return combine(dimensionKey, loadByRole(institutionId, roleIds, dimensionKey), roleIds);
    }

    /**
     * 合并同一维度下多个角色的档位：取最宽的档位，自定义白名单并集叠加。
     *
     * <p>只要有一个角色未配置，整体不限制（返回 null）。否则档位取最宽的一档，
     * 白名单取所有自定义角色所选节点的并集——受限集合 = 锚点(档位) ∪ 白名单，
     * 所以档位比自定义更宽时白名单仍然叠加（如「部门级」+「自定义 11」= 本部门 ∪ 11），
     * 这样多角色取并集的语义才成立。</p>
     *
     * <p>「企业级」不能像早期那样一遇到就提前返回不限制：它的覆盖范围只是本机构，
     * 而「企业及以下级」还包含下级组织，后者更宽。所以这里先收集最宽档位，
     * 循环结束后才判断——最宽档位仍是「企业级」时才算不限制，否则按该档位收窄。</p>
     */
    public static ResolvedDataScope combine(String dimensionKey,
                                            Map<Long, List<RoleDataScopeEntity>> rowsByRole,
                                            Collection<Long> roleIds) {
        Set<Long> customValues = new LinkedHashSet<>();
        String widest = null;
        for (Long roleId : roleIds) {
            List<RoleDataScopeEntity> rows = rowsByRole.get(roleId);
            // 未配置 = 不限制
            if (rows == null || rows.isEmpty()) {
                return null;
            }
            String level = rows.get(0).getScopeLevel();
            if (!DataScopeLevel.isValid(level)) {
                // 脏数据按最宽的「企业级」处理会让权限意外放大，按最窄的「自定义空集」处理更安全
                level = DataScopeLevel.CUSTOM;
            }
            if (DataScopeLevel.CUSTOM.equals(level)) {
                for (RoleDataScopeEntity row : rows) {
                    Long value = row.getScopeValue();
                    if (value != null && value != 0L) {
                        customValues.add(value);
                    }
                }
            }
            if (widest == null || DataScopeLevel.rank(level) < DataScopeLevel.rank(widest)) {
                widest = level;
            }
        }
        // 最宽档位是「企业级」= 与既有机构收窄等价，视为不限制；其余档位按锚点收窄
        if (widest == null || DataScopeLevel.ALL.equals(widest)) {
            return null;
        }
        return new ResolvedDataScope(dimensionKey, widest, true, Set.copyOf(customValues));
    }

    /**
     * 登录机构的祖先链，顺序为「根 → 自己」。
     *
     * <p>{@code org_path} 形如 {@code /1/12/}；历史行可能为空串（V136 之前），此时退化为
     * 只查登录机构自身，与升级前的行为一致。</p>
     */
    private List<Long> ancestorChain(Long institutionId) {
        List<Long> chain = new ArrayList<>();
        InstitutionEntity institution = institutionMapper.selectById(institutionId);
        String orgPath = institution == null ? null : institution.getOrgPath();
        if (orgPath != null && !orgPath.isBlank()) {
            for (String part : orgPath.split("/")) {
                if (part.isBlank() || chain.size() >= MAX_ANCESTOR_DEPTH) {
                    continue;
                }
                try {
                    chain.add(Long.parseLong(part.trim()));
                } catch (NumberFormatException ignored) {
                    // 路径被写坏时忽略这一段，不影响其余祖先
                }
            }
        }
        if (chain.isEmpty()) {
            chain.add(institutionId);
        } else if (!chain.contains(institutionId)) {
            chain.add(institutionId);
        }
        return chain;
    }
}
