package com.cornerstone.core.auth.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cornerstone.core.auth.context.AuthContext;
import com.cornerstone.core.auth.domain.RoleEntity;
import com.cornerstone.core.auth.dto.RoleCreateRequest;
import com.cornerstone.core.auth.dto.RolePageQuery;
import com.cornerstone.core.auth.dto.RoleUpdateRequest;
import com.cornerstone.core.auth.dto.RoleView;
import com.cornerstone.core.auth.mapper.RoleMapper;
import com.cornerstone.core.auth.service.AuthApplicationService;
import com.cornerstone.core.auth.service.SystemRoleService;
import com.cornerstone.core.common.api.PageResult;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.model.QueryDefinition;
import com.cornerstone.core.system.service.JobTemplateService;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SystemRoleServiceImpl implements SystemRoleService {

    private static final String ACTIVE = "active";
    private static final String PLATFORM_ADMIN = "PLATFORM_ADMIN";

    /** 角色列表：可查字段、可排序字段与默认序全部由实体注解推导 */
    private static final QueryDefinition<RoleEntity> QUERY = QueryDefinition.of(RoleEntity.class);

    private final RoleMapper roleMapper;
    private final AuthApplicationService authApplicationService;
    /** 可选：创建角色时按 templateId 套用岗位模板；单测可传 null */
    private final JobTemplateService jobTemplateService;

    @Autowired
    public SystemRoleServiceImpl(RoleMapper roleMapper, AuthApplicationService authApplicationService,
                                 JobTemplateService jobTemplateService) {
        this.roleMapper = roleMapper;
        this.authApplicationService = authApplicationService;
        this.jobTemplateService = jobTemplateService;
    }

    /** 兼容未装配岗位模板服务的调用点（如单测手工构造）。 */
    public SystemRoleServiceImpl(RoleMapper roleMapper, AuthApplicationService authApplicationService) {
        this(roleMapper, authApplicationService, null);
    }

    @Override
    public List<RoleView> listRoles() {
        return roleMapper.selectList(new LambdaQueryWrapper<RoleEntity>()
                .orderByAsc(RoleEntity::getRoleCode))
            .stream()
            .map(this::toView)
            .toList();
    }

    @Override
    public PageResult<RoleView> pageRoles(RolePageQuery query) {
        QueryWrapper<RoleEntity> wrapper = QUERY.newWrapper();
        // 关键字候选字段由实体 keyword=true 声明，列表配置只能在其中收窄
        QUERY.applyKeyword(wrapper, query.getKeyword(), query.getKeywordFields());
        String status = normalize(query.getStatus());
        if (status != null && !status.isBlank()) {
            wrapper.eq(QUERY.column("status"), status);
        }
        QUERY.apply(wrapper, query);

        Page<RoleEntity> page = roleMapper.selectPage(
            query.toPage(), wrapper);
        return PageResult.of(page, this::toView);
    }

    @Override
    @Transactional
    public RoleView createRole(RoleCreateRequest request) {
        assertUniqueRoleCode(normalize(request.roleCode()));
        RoleEntity entity = new RoleEntity();
        entity.setRoleCode(normalize(request.roleCode()));
        entity.setRoleName(normalize(request.roleName()));
        entity.setPermissionCodes(joinPermissionCodes(request.permissionCodes()));
        entity.setStatus(defaultStatus(request.status()));
        entity.setRemark(request.remark());
        entity.setDeleted(Boolean.FALSE);
        try {
            roleMapper.insert(entity);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "角色编码已存在：" + entity.getRoleCode());
        }
        if (request.templateId() != null && jobTemplateService != null) {
            // 与角色创建同事务：模板不存在或校验失败时角色一并回滚，不留半成品
            jobTemplateService.applyToRole(entity.getId(), request.templateId(), null);
        }
        return toView(entity);
    }

    @Override
    @Transactional
    public RoleView updateRole(Long id, RoleUpdateRequest request) {
        RoleEntity entity = requireRole(id);
        assertCanModifyRole(entity);
        entity.setRoleName(normalize(request.roleName()));
        entity.setPermissionCodes(joinPermissionCodes(request.permissionCodes()));
        entity.setStatus(normalize(request.status()));
        entity.setRemark(request.remark());
        roleMapper.updateById(entity);
        // 权限码与状态都写进了持有者令牌，改完必须按角色反查踢掉在线会话
        authApplicationService.invalidateUserSessionsByRole(id);
        return toView(entity);
    }

    private RoleEntity requireRole(Long id) {
        RoleEntity entity = roleMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "角色不存在：" + id);
        }
        return entity;
    }

    /**
     * 非平台管理员不得改动平台管理员角色（否则可借角色管理接管平台权限）。
     * 无登录上下文（单测直接构造）时不拦，运行时请求一定带认证主体。
     */
    private void assertCanModifyRole(RoleEntity entity) {
        if (!PLATFORM_ADMIN.equalsIgnoreCase(entity.getRoleCode())) {
            return;
        }
        boolean isPlatformAdmin = AuthContext.currentUser()
            .map(user -> user.roles() != null && user.roles().contains(PLATFORM_ADMIN))
            .orElse(true);
        if (!isPlatformAdmin) {
            throw new BusinessException(ResultCode.FORBIDDEN, "只有平台管理员可以修改平台管理员角色");
        }
    }

    private void assertUniqueRoleCode(String roleCode) {
        Long count = roleMapper.selectCount(new LambdaQueryWrapper<RoleEntity>()
            .eq(RoleEntity::getRoleCode, roleCode));
        if (count != null && count > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "角色编码已存在：" + roleCode);
        }
    }

    private RoleView toView(RoleEntity entity) {
        return new RoleView(
            entity.getId(),
            entity.getRoleCode(),
            entity.getRoleName(),
            splitPermissionCodes(entity.getPermissionCodes()),
            entity.getStatus(),
            entity.getRemark(),
            entity.getDataScopeScheme()
        );
    }

    private String joinPermissionCodes(List<String> permissionCodes) {
        return permissionCodes == null ? "" : permissionCodes.stream()
            .map(this::normalize)
            .filter(value -> value != null && !value.isBlank())
            .distinct()
            .reduce((left, right) -> left + "," + right)
            .orElse("");
    }

    private List<String> splitPermissionCodes(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return Arrays.stream(raw.split(","))
            .map(String::trim)
            .filter(value -> !value.isBlank())
            .toList();
    }

    private String defaultStatus(String status) {
        String normalized = normalize(status);
        return normalized == null || normalized.isBlank() ? ACTIVE : normalized;
    }

    private String normalize(String value) {
        return value == null ? null : value.trim();
    }
}
