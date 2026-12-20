package com.cornerstone.core.auth.scope;

import com.cornerstone.core.system.service.RoleDataScopeSchemeService;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * 数据范围快照解析的唯一入口：登录签发与权限洞察（离线解释）共用。
 *
 * <p>口径与 {@code UserAccessTokenService} 原有私有方法一致：</p>
 * <ol>
 *   <li>平台管理员直接短路（空表 = 不限制，方案不能授予它）；</li>
 *   <li>按「角色显式方案 &gt; 端默认方案」解析参与维度；</li>
 *   <li>每个维度只用<b>参与该维度</b>的角色喂给解析器合并——未参与的角色不能被当成
 *       「未配置 → 不限制」，否则会把方案边界放大。</li>
 * </ol>
 *
 * <p>两条出口的差异：<b>登录快照不展开动态档位</b>——RELATED 档位只写档位本身，
 * 由 {@code AuthApplicationServiceImpl} 在每次请求时按当前业务关系现算，
 * 换班/加任课才能立即生效；<b>离线解释则就地展开</b>，展示给管理员的就是最终可见范围。</p>
 */
@Component("dataScopeSnapshotResolver")
public class DataScopeSnapshotResolver {

    private static final String PLATFORM_ADMIN_ROLE = "PLATFORM_ADMIN";

    private final RoleDataScopeSchemeService roleDataScopeSchemeService;
    private final List<RoleDataScopeResolver> resolvers;
    private final List<RoleDataScopeAssignmentExpander> expanders;

    public DataScopeSnapshotResolver(RoleDataScopeSchemeService roleDataScopeSchemeService,
                                     List<RoleDataScopeResolver> resolvers,
                                     List<RoleDataScopeAssignmentExpander> expanders) {
        this.roleDataScopeSchemeService = roleDataScopeSchemeService;
        this.resolvers = resolvers == null ? List.of() : resolvers;
        this.expanders = expanders == null ? List.of() : expanders;
    }

    /**
     * 登录快照口径：只保留受限维度（RELATED 保持档位本身、不展开），其余维度缺席
     * （守卫回退到机构默认口径）。
     */
    public Map<String, DataScopeAssignment> resolveLoginSnapshot(DataScopeContext context,
                                                                 Set<String> roleCodes,
                                                                 String portal) {
        Map<String, DataScopeAssignment> result = new LinkedHashMap<>();
        if (roleCodes == null || roleCodes.contains(PLATFORM_ADMIN_ROLE)) {
            return result;
        }
        for (DimensionResolution resolution : resolveDetailed(context, roleCodes, portal)) {
            ResolvedDataScope combined = resolution.combined();
            if (combined != null && combined.restricted()) {
                String level = DataScopeLevel.isValid(combined.level())
                    ? combined.level()
                    : DataScopeLevel.CUSTOM;
                result.put(resolution.dimensionKey(),
                    new DataScopeAssignment(level, combined.values()));
            }
        }
        return result;
    }

    /**
     * 洞察口径：逐维度给出参与角色、每个角色单独的配置情况、合并结果与展开结果。
     * 平台管理员或未参与任何维度的用户返回空表。
     */
    public List<DimensionResolution> resolveDetailed(DataScopeContext context,
                                                     Set<String> roleCodes,
                                                     String portal) {
        if (context == null || roleCodes == null || roleCodes.isEmpty()
            || roleCodes.contains(PLATFORM_ADMIN_ROLE)) {
            return List.of();
        }
        RoleSchemeAssignment scheme =
            roleDataScopeSchemeService.resolveForRoles(context.roleIds(), portal);
        List<DimensionResolution> result = new ArrayList<>();
        for (RoleDataScopeResolver resolver : resolvers) {
            String dimensionKey = resolver.dimensionKey();
            Set<Long> participating =
                scheme.participatingRoles(dimensionKey, context.roleIds());
            if (participating.isEmpty()) {
                // 没有任何角色参与该维度：整个维度跳过，由守卫回退到机构默认口径
                continue;
            }
            // 逐角色单独解析，用于洞察展示「谁配了、谁没配（未配置会把整体放大成不限制）」
            Map<Long, ResolvedDataScope> perRole = new LinkedHashMap<>();
            for (Long roleId : participating) {
                perRole.put(roleId, resolver.resolve(context.withRoleIds(Set.of(roleId))));
            }
            ResolvedDataScope combined = resolver.resolve(context.withRoleIds(participating));
            DataScopeAssignment expanded = null;
            if (combined != null && combined.restricted()) {
                String level = DataScopeLevel.isValid(combined.level())
                    ? combined.level()
                    : DataScopeLevel.CUSTOM;
                expanded = DataScopeExpanders.expand(expanders, context,
                    Map.of(dimensionKey, new DataScopeAssignment(level, combined.values())))
                    .get(dimensionKey);
            }
            // perRole 的值可能为 null（未配置角色），不能用 Map.copyOf（禁 null 值）
            result.add(new DimensionResolution(dimensionKey, Set.copyOf(participating),
                Collections.unmodifiableMap(new LinkedHashMap<>(perRole)), combined, expanded));
        }
        return result;
    }

    /**
     * 一个维度对某个账号的完整解析结果。
     *
     * @param participatingRoleIds 参与该维度的角色（按角色方案解析）
     * @param perRole              每个角色单独解析的结果；null = 该角色未配置（会把整体放大成不限制）
     * @param combined             全部参与角色一起解析的真实结果；null 或 restricted=false = 不限制
     * @param finalAssignment      动态档位展开后的最终赋值；null = 不限制
     */
    public record DimensionResolution(
        String dimensionKey,
        Set<Long> participatingRoleIds,
        Map<Long, ResolvedDataScope> perRole,
        ResolvedDataScope combined,
        DataScopeAssignment finalAssignment
    ) {
        /** 最终是否受限（有白名单/档位收窄）。 */
        public boolean restricted() {
            return finalAssignment != null;
        }

        /** 参与但未配置的角色：它们是把整体放大成不限制的来源。 */
        public Set<Long> unconfiguredRoleIds() {
            Set<Long> result = new LinkedHashSet<>();
            for (Map.Entry<Long, ResolvedDataScope> entry : perRole.entrySet()) {
                if (entry.getValue() == null || !entry.getValue().restricted()) {
                    result.add(entry.getKey());
                }
            }
            return result;
        }
    }
}
