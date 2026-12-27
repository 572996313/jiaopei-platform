package com.cornerstone.core.tenant.service.support;

import com.cornerstone.core.auth.context.AuthContext;
import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.system.list.ListQueryContext;
import com.cornerstone.core.system.list.ListQueryGuard;
import com.cornerstone.core.tenant.domain.InstitutionEntity;
import com.cornerstone.core.tenant.mapper.InstitutionMapper;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 组织架构通用列表的前置校验 hook（配置键 INSTITUTION_TREE_GUARD）。
 *
 * <p>保持原组织树接口的可见范围语义：平台管理员全量；其他账号只返回自己所在节点及其
 * 子树（{@code org_path} 前缀匹配）。与 {@code ORG_SCOPE} 固定过滤的区别在于那只是
 * 登录机构单点等值，组织页要的是「本节点及以下」整棵子树。迁移前存量行的
 * {@code org_path} 为空时兜底只返回自己一行，避免拼出意外的全表条件。</p>
 */
@Component
public class InstitutionTreeScopeGuard implements ListQueryGuard {

    public static final String KEY = "INSTITUTION_TREE_GUARD";

    private static final String PLATFORM_ADMIN_ROLE = "PLATFORM_ADMIN";

    private final InstitutionMapper institutionMapper;

    public InstitutionTreeScopeGuard(InstitutionMapper institutionMapper) {
        this.institutionMapper = institutionMapper;
    }

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public boolean apply(ListQueryContext context) {
        AuthenticatedUser user = AuthContext.currentUser().orElse(null);
        if (user == null || isPlatformAdmin(user)) {
            return true;
        }
        if (user.orgId() == null) {
            return false;
        }
        InstitutionEntity self = institutionMapper.selectById(user.orgId());
        if (self == null || Boolean.TRUE.equals(self.getDeleted())) {
            return false;
        }
        String selfPath = self.getOrgPath();
        if (selfPath == null || selfPath.isBlank()) {
            // 存量行路径缺失时兜底只返回自己，避免 likeRight(null) 放宽成全表
            context.wrapper().eq(context.definition().column("id"), user.orgId());
            return true;
        }
        context.wrapper().likeRight(context.definition().column("orgPath"), selfPath);
        return true;
    }

    private static boolean isPlatformAdmin(AuthenticatedUser user) {
        return user.roles() != null && user.roles().contains(PLATFORM_ADMIN_ROLE);
    }
}
