package com.cornerstone.core.auth.security;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.auth.domain.RoleEntity;
import com.cornerstone.core.auth.domain.UserAccountEntity;
import com.cornerstone.core.auth.domain.UserRoleRelEntity;
import com.cornerstone.core.auth.dto.LoginResponse;
import com.cornerstone.core.auth.mapper.RoleMapper;
import com.cornerstone.core.auth.mapper.UserAccountMapper;
import com.cornerstone.core.auth.mapper.UserRoleRelMapper;
import com.cornerstone.core.auth.scope.DataScopeAssignment;
import com.cornerstone.core.auth.scope.DataScopeContext;
import com.cornerstone.core.auth.scope.DataScopeLevel;
import com.cornerstone.core.auth.scope.ResolvedDataScope;
import com.cornerstone.core.auth.scope.RoleDataScopeResolver;
import com.cornerstone.core.auth.scope.RoleSchemeAssignment;
import com.cornerstone.core.auth.service.AuthApplicationService;
import com.cornerstone.core.auth.service.PortalResolver;
import com.cornerstone.core.auth.service.TokenCacheService;
import com.cornerstone.core.system.service.RoleDataScopeSchemeService;
import com.cornerstone.core.system.service.SystemConfigService;
import com.cornerstone.core.system.feature.FeatureGrantService;
import com.cornerstone.core.system.feature.FeatureGrantService.RoleFeatureSnapshot;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;

/**
 * 为已通过身份校验的用户统一签发访问令牌(账号密码登录与微信小程序登录共用):
 * 加载角色权限快照 → 签发 JWT 并写入 Redis 会话 → 更新最近登录时间 → 组装登录响应。
 */
@Component
public class UserAccessTokenService {

    private static final String PLATFORM_ADMIN_ROLE = "PLATFORM_ADMIN";
    /** 校区维度标识：兼容字段 dataScopeKey/dataScopeIds 只镜像这一维度 */
    private static final String CAMPUS_DIMENSION_KEY = "CAMPUS";

    private final UserAccountMapper userAccountMapper;
    private final RoleMapper roleMapper;
    private final UserRoleRelMapper userRoleRelMapper;
    private final TokenCacheService tokenCacheService;
    private final JwtTokenService jwtTokenService;
    private final SystemConfigService systemConfigService;
    /** 页面功能授权快照：登录时把角色的功能集合写入会话 */
    private final FeatureGrantService featureGrantService;
    /** 各业务模块提供的端判定，按装配顺序取第一个非空结果 */
    private final List<PortalResolver> portalResolvers;
    /** 各业务模块提供的数据范围解析；没有实现 = 不限制（模块未装配时行为不变） */
    private final List<RoleDataScopeResolver> roleDataScopeResolvers;
    /** 角色数据范围方案：决定角色参与哪些维度（替代早期写死的「仅管理后台」判断） */
    private final RoleDataScopeSchemeService roleDataScopeSchemeService;

    public UserAccessTokenService(UserAccountMapper userAccountMapper, RoleMapper roleMapper,
                                  UserRoleRelMapper userRoleRelMapper, TokenCacheService tokenCacheService,
                                  JwtTokenService jwtTokenService, SystemConfigService systemConfigService,
                                  FeatureGrantService featureGrantService,
                                  List<PortalResolver> portalResolvers,
                                  List<RoleDataScopeResolver> roleDataScopeResolvers,
                                  RoleDataScopeSchemeService roleDataScopeSchemeService) {
        this.userAccountMapper = userAccountMapper;
        this.roleMapper = roleMapper;
        this.userRoleRelMapper = userRoleRelMapper;
        this.tokenCacheService = tokenCacheService;
        this.jwtTokenService = jwtTokenService;
        this.systemConfigService = systemConfigService;
        this.featureGrantService = featureGrantService;
        this.portalResolvers = portalResolvers;
        this.roleDataScopeResolvers = roleDataScopeResolvers;
        this.roleDataScopeSchemeService = roleDataScopeSchemeService;
    }

    public LoginResponse issue(UserAccountEntity user) {
        RolePermissionSnapshot snapshot = loadRolePermissionSnapshot(user.getId());

        Integer tokenExpireHours = systemConfigService.getIntConfig("auth.token.expire_hours", 12);
        String portal = resolvePortal(user.getRegisterSource(), snapshot.roleCodes());
        Map<String, DataScopeAssignment> dataScopes = resolveDataScopes(
            new DataScopeContext(user.getId(), user.getInstitutionId(), user.getDepartmentId(),
                snapshot.roleIds()),
            snapshot.roleCodes(), portal);
        // 校区维度的兼容字段与 dataScopes 同源，老守卫（CampusScopeGuard）与前端 educationScope 无需改动
        DataScopeAssignment campus = dataScopes.get(CAMPUS_DIMENSION_KEY);
        AuthenticatedUser authenticatedUser = new AuthenticatedUser(
            user.getId(),
            user.getInstitutionId(),
            user.getUsername(),
            snapshot.roleCodes(),
            snapshot.permissionCodes(),
            Boolean.TRUE.equals(user.getForceChangePassword()),
            portal,
            campus == null ? null : CAMPUS_DIMENSION_KEY,
            campus == null ? null : Set.copyOf(campus.values()),
            user.getDepartmentId(),
            Map.copyOf(dataScopes),
            snapshot.featureIds(),
            snapshot.featureKeys()
        );
        String accessToken = jwtTokenService.issue(authenticatedUser, tokenExpireHours, TimeUnit.HOURS);
        tokenCacheService.storeToken(accessToken, authenticatedUser, tokenExpireHours, TimeUnit.HOURS);

        user.setLastLoginAt(LocalDateTime.now());
        userAccountMapper.updateById(user);

        return new LoginResponse(
            user.getId(),
            user.getInstitutionId(),
            user.getUsername(),
            user.getDisplayName(),
            new ArrayList<>(snapshot.roleCodes()),
            new ArrayList<>(snapshot.permissionCodes()),
            "Bearer",
            accessToken,
            effectiveForceChangePassword(user),
            portal
        );
    }

    /**
     * 端归属:端是比角色高一级的维度,决定该用户看到哪一套功能清单(菜单树)。
     * 底座只认识 admin,具体归属交给各业务模块注册的 {@link PortalResolver}。
     */
    public String resolvePortal(String registerSource, Set<String> roleCodes) {
        for (PortalResolver resolver : portalResolvers) {
            String portal = resolver.resolve(registerSource, roleCodes);
            if (portal != null && !portal.isBlank()) {
                return portal;
            }
        }
        return PortalResolver.ADMIN;
    }

    /**
     * 对外返回的"需强制改密"为生效值：用户标志记录初始密码未轮换这一事实，
     * 总开关 auth.password.force_change_enabled 只控制是否执行拦截。
     */
    public boolean effectiveForceChangePassword(UserAccountEntity user) {
        Boolean enabled = systemConfigService.getBooleanConfig(AuthApplicationService.FORCE_CHANGE_ENABLED_KEY, true);
        return Boolean.TRUE.equals(enabled) && Boolean.TRUE.equals(user.getForceChangePassword());
    }

    public record RolePermissionSnapshot(
        Set<String> roleCodes,
        Set<String> permissionCodes,
        List<Long> roleIds,
        Set<Long> featureIds,
        Set<String> featureKeys
    ) {
        public RolePermissionSnapshot(Set<String> roleCodes, Set<String> permissionCodes) {
            this(roleCodes, permissionCodes, List.of(), Set.of(), Set.of());
        }

        public RolePermissionSnapshot(Set<String> roleCodes, Set<String> permissionCodes, List<Long> roleIds) {
            this(roleCodes, permissionCodes, roleIds, Set.of(), Set.of());
        }

        public RolePermissionSnapshot(Set<String> roleCodes, Set<String> permissionCodes,
                                      List<Long> roleIds, Set<Long> featureIds) {
            this(roleCodes, permissionCodes, roleIds, featureIds, Set.of());
        }
    }

    /**
     * 数据范围按「角色挂载的方案」决定参与哪些维度：方案是数据，不再是写死的端判断。
     * 小程序家长/学生端的默认方案不含任何维度（按绑定关系看数据），角色可以单独挂其他方案。
     * 平台管理员不受限；多角色取维度并集，同一维度只用参与该维度的角色做合并，
     * 未参与的角色不能被当成「未配置 → 不限制」。
     */
    private Map<String, DataScopeAssignment> resolveDataScopes(DataScopeContext context,
                                                               Set<String> roleCodes, String portal) {
        Map<String, DataScopeAssignment> result = new LinkedHashMap<>();
        if (roleCodes.contains(PLATFORM_ADMIN_ROLE)) {
            return result;
        }
        RoleSchemeAssignment scheme =
            roleDataScopeSchemeService.resolveForRoles(context.roleIds(), portal);
        for (RoleDataScopeResolver resolver : roleDataScopeResolvers) {
            Set<Long> participating = scheme.participatingRoles(resolver.dimensionKey(), context.roleIds());
            if (participating.isEmpty()) {
                // 当前用户没有任何角色参与该维度：整个维度跳过，由守卫回退到机构默认口径
                continue;
            }
            ResolvedDataScope scope = resolver.resolve(context.withRoleIds(participating));
            if (scope == null || !scope.restricted()) {
                continue;
            }
            String level = DataScopeLevel.isValid(scope.level()) ? scope.level() : DataScopeLevel.CUSTOM;
            result.put(scope.dimensionKey(),
                new DataScopeAssignment(level, Set.copyOf(scope.values())));
        }
        return result;
    }

    private RolePermissionSnapshot loadRolePermissionSnapshot(Long userId) {
        List<UserRoleRelEntity> relations = userRoleRelMapper.selectList(new LambdaQueryWrapper<UserRoleRelEntity>()
            .eq(UserRoleRelEntity::getUserId, userId));
        if (relations.isEmpty()) {
            return new RolePermissionSnapshot(Set.of(), Set.of(), List.of(), Set.of(), Set.of());
        }
        List<Long> roleIds = relations.stream()
            .map(UserRoleRelEntity::getRoleId)
            .distinct()
            .toList();
        List<RoleEntity> roles = roleMapper.selectBatchIds(roleIds).stream()
            .filter(role -> "active".equalsIgnoreCase(role.getStatus()))
            .toList();
        Set<String> roleCodes = new LinkedHashSet<>();
        List<Long> activeRoleIds = new ArrayList<>();
        for (RoleEntity role : roles) {
            roleCodes.add(role.getRoleCode());
            activeRoleIds.add(role.getId());
        }
        // 页面功能是权限的主来源：功能携带的旧权限码派生给前端按钮与过渡期旧接口。
        // 角色 CSV 中尚未被任何功能接管的码继续保留（小程序 miniapp:access 属此类），
        // 已被功能接管的码不再从 CSV 二次放行，否则收回功能后旧码仍会继续生效。
        RoleFeatureSnapshot featureSnapshot = featureGrantService.loadForRoles(activeRoleIds);
        Set<String> permissionCodes = new LinkedHashSet<>(featureSnapshot.legacyPermissionCodes());
        Set<String> featureOwnedCodes = featureGrantService.allLegacyCodes();
        for (RoleEntity role : roles) {
            for (String code : splitPermissionCodes(role.getPermissionCodes())) {
                if (!featureOwnedCodes.contains(code)) {
                    permissionCodes.add(code);
                }
            }
        }
        return new RolePermissionSnapshot(roleCodes, permissionCodes, List.copyOf(activeRoleIds),
            featureSnapshot.featureIds(), featureSnapshot.featureKeys());
    }

    private List<String> splitPermissionCodes(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return java.util.Arrays.stream(raw.split(","))
            .map(String::trim)
            .filter(value -> !value.isBlank())
            .distinct()
            .toList();
    }
}
