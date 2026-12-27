package com.cornerstone.core.system.list;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.auth.context.AuthContext;
import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.auth.domain.UserAccountEntity;
import com.cornerstone.core.auth.mapper.UserAccountMapper;
import com.cornerstone.core.common.security.SensitiveRevealSupport;
import com.cornerstone.core.common.web.ExternalIdParser;
import com.cornerstone.core.tenant.domain.InstitutionEntity;
import com.cornerstone.core.tenant.mapper.InstitutionMapper;
import com.cornerstone.core.tenant.service.support.DepartmentScopeGuard;
import com.cornerstone.core.tenant.service.support.OrgScopeGuard;
import com.cornerstone.core.tenant.service.support.TenantTreeSql;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 底座旧版列表资源的查看明文取行：账号管理（后台/小程序）与组织架构树。
 *
 * <p>过滤条件与各自旧列表接口保持一致：账号按机构/部门/注册来源与组织、部门数据范围收窄；
 * 组织树按平台管理员全量、其他账号仅本节点及子树收窄。</p>
 */
@Component
public class CoreLegacyListRevealProvider implements LegacyListRevealProvider {

    private static final Set<String> RESOURCE_CODES = Set.of(
        "system-users", "system-users-miniapp", "system-organizations");

    private final UserAccountMapper userAccountMapper;
    private final InstitutionMapper institutionMapper;

    public CoreLegacyListRevealProvider(UserAccountMapper userAccountMapper,
                                        InstitutionMapper institutionMapper) {
        this.userAccountMapper = userAccountMapper;
        this.institutionMapper = institutionMapper;
    }

    @Override
    public boolean supports(String resourceCode) {
        return resourceCode != null && RESOURCE_CODES.contains(resourceCode);
    }

    @Override
    public Class<?> entityType(String resourceCode) {
        return "system-organizations".equals(resourceCode)
            ? InstitutionEntity.class : UserAccountEntity.class;
    }

    @Override
    public Object loadVisibleRow(String resourceCode, Long id, Map<String, String> params) {
        if ("system-organizations".equals(resourceCode)) {
            return loadVisibleInstitution(id);
        }
        return loadVisibleUser(resourceCode, id, params);
    }

    private UserAccountEntity loadVisibleUser(String resourceCode, Long id, Map<String, String> params) {
        LambdaQueryWrapper<UserAccountEntity> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(UserAccountEntity::getId, id);
        Long institutionId = ExternalIdParser.parseOptional(param(params, "institutionId"), "institutionId");
        if (institutionId != null) {
            OrgScopeGuard.assertFilterable(institutionId, "用户");
            wrapper.eq(UserAccountEntity::getInstitutionId, institutionId);
        }
        if ("true".equalsIgnoreCase(param(params, "unassignedDepartment"))) {
            wrapper.isNull(UserAccountEntity::getDepartmentId);
        } else {
            Long departmentId = ExternalIdParser.parseOptional(param(params, "departmentId"), "departmentId");
            if (departmentId != null) {
                wrapper.inSql(UserAccountEntity::getDepartmentId,
                    TenantTreeSql.departmentSubtreeSql(departmentId));
            }
        }
        String registerSource = param(params, "registerSource");
        if (StringUtils.hasText(registerSource)) {
            wrapper.eq(UserAccountEntity::getRegisterSource, registerSource.trim().toUpperCase());
        } else if ("system-users-miniapp".equals(resourceCode)) {
            wrapper.eq(UserAccountEntity::getRegisterSource, "WECHAT_MINIAPP");
        }
        OrgScopeGuard.apply(wrapper, UserAccountEntity::getInstitutionId);
        if (DepartmentScopeGuard.assignment() != null) {
            DepartmentScopeGuard.apply(wrapper,
                UserAccountEntity::getInstitutionId,
                UserAccountEntity::getDepartmentId,
                UserAccountEntity::getId);
        }
        return userAccountMapper.selectOne(wrapper);
    }

    private InstitutionEntity loadVisibleInstitution(Long id) {
        InstitutionEntity entity = institutionMapper.selectById(id);
        if (entity == null || Boolean.TRUE.equals(entity.getDeleted())) {
            return null;
        }
        AuthenticatedUser user = AuthContext.currentUser().orElse(null);
        if (user == null || SensitiveRevealSupport.isPlatformAdmin(user.roles())) {
            return entity;
        }
        if (user.orgId() == null) {
            return null;
        }
        InstitutionEntity self = institutionMapper.selectById(user.orgId());
        if (self == null || Boolean.TRUE.equals(self.getDeleted())) {
            return null;
        }
        if (entity.getId().equals(self.getId())) {
            return entity;
        }
        String selfPath = self.getOrgPath();
        String entityPath = entity.getOrgPath();
        if (!StringUtils.hasText(selfPath) || !StringUtils.hasText(entityPath)
            || !entityPath.startsWith(selfPath)) {
            return null;
        }
        return entity;
    }

    private static String param(Map<String, String> params, String name) {
        return params == null ? null : params.get(name);
    }
}
