package com.cornerstone.core.common.security;

import com.cornerstone.core.auth.context.AuthContext;
import java.util.Set;

/**
 * 敏感数据「查看明文」能力判定。
 *
 * <p>系统能力键 {@code sensitive-reveal} 由隐藏页「系统能力」统一授权；平台管理员不受功能键限制。
 * 通用列表的脱敏单元格小眼睛、reveal 接口以及列表配置 PLAIN 覆盖都以本判定为准。</p>
 */
public final class SensitiveRevealSupport {

    /** 系统能力键：敏感字段查看明文 */
    public static final String FEATURE_KEY = "sensitive-reveal";

    private static final String PLATFORM_ADMIN = "PLATFORM_ADMIN";

    private SensitiveRevealSupport() {
    }

    /** 当前登录用户是否具备查看敏感明文的资格（平台管理员或持有 sensitive-reveal 功能）。 */
    public static boolean canRevealCurrentUser() {
        return AuthContext.currentUser()
            .map(user -> isPlatformAdmin(user.roles())
                || (user.featureKeys() != null && user.featureKeys().contains(FEATURE_KEY)))
            .orElse(false);
    }

    public static boolean isPlatformAdmin(Set<String> roles) {
        return roles != null && roles.contains(PLATFORM_ADMIN);
    }
}
