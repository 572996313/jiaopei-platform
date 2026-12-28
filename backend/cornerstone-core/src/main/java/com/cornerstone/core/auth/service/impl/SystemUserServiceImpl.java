package com.cornerstone.core.auth.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cornerstone.core.auth.context.AuthContext;
import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.auth.domain.RoleEntity;
import com.cornerstone.core.auth.domain.UserAccountEntity;
import com.cornerstone.core.auth.domain.UserRoleRelEntity;
import com.cornerstone.core.auth.dto.ResetPasswordResponse;
import com.cornerstone.core.auth.dto.UserCreateRequest;
import com.cornerstone.core.auth.dto.UserPageQuery;
import com.cornerstone.core.auth.dto.UserRoleUpdateRequest;
import com.cornerstone.core.auth.dto.UserScopeTreeNode;
import com.cornerstone.core.auth.dto.UserStatusUpdateRequest;
import com.cornerstone.core.auth.dto.UserUpdateRequest;
import com.cornerstone.core.auth.dto.UserView;
import com.cornerstone.core.auth.event.UserAccountDeregisteredEvent;
import com.cornerstone.core.auth.mapper.AuthInvitationMapper;
import com.cornerstone.core.auth.mapper.RoleMapper;
import com.cornerstone.core.auth.mapper.UserAccountMapper;
import com.cornerstone.core.auth.mapper.UserRoleRelMapper;
import com.cornerstone.core.auth.service.AuthApplicationService;
import com.cornerstone.core.auth.service.SystemUserService;
import com.cornerstone.core.common.api.PageResult;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.model.QueryDefinition;
import com.cornerstone.core.common.status.CommonStatus;
import com.cornerstone.core.common.security.DataMasking;
import com.cornerstone.core.tenant.domain.DepartmentEntity;
import com.cornerstone.core.tenant.domain.InstitutionEntity;
import com.cornerstone.core.tenant.mapper.DepartmentMapper;
import com.cornerstone.core.tenant.mapper.InstitutionMapper;
import com.cornerstone.core.tenant.service.support.DepartmentScopeGuard;
import com.cornerstone.core.tenant.service.support.OrgScopeGuard;
import com.cornerstone.core.tenant.service.support.TenantTreeSql;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SystemUserServiceImpl implements SystemUserService {

    private static final String DEFAULT_INITIAL_PASSWORD = "Init@123456";
    /** 平台管理员角色编码:注销账号时用它判断"是否最后一个能管系统的人" */
    private static final String PLATFORM_ADMIN_ROLE = "PLATFORM_ADMIN";

    /** 用户列表：可查字段、可排序字段与默认序全部由实体注解推导，机构范围仍由具名参数与权限决定 */
    private static final QueryDefinition<UserAccountEntity> QUERY =
        QueryDefinition.of(UserAccountEntity.class);

    private final UserAccountMapper userAccountMapper;
    private final RoleMapper roleMapper;
    private final UserRoleRelMapper userRoleRelMapper;
    private final InstitutionMapper institutionMapper;
    private final DepartmentMapper departmentMapper;
    private final AuthInvitationMapper invitationMapper;
    private final PasswordEncoder passwordEncoder;
    private final AuthApplicationService authApplicationService;
    private final ApplicationEventPublisher eventPublisher;

    public SystemUserServiceImpl(UserAccountMapper userAccountMapper, RoleMapper roleMapper,
                                 UserRoleRelMapper userRoleRelMapper, InstitutionMapper institutionMapper,
                                 DepartmentMapper departmentMapper,
                                 AuthInvitationMapper invitationMapper,
                                 PasswordEncoder passwordEncoder,
                                 AuthApplicationService authApplicationService,
                                 ApplicationEventPublisher eventPublisher) {
        this.userAccountMapper = userAccountMapper;
        this.roleMapper = roleMapper;
        this.userRoleRelMapper = userRoleRelMapper;
        this.institutionMapper = institutionMapper;
        this.departmentMapper = departmentMapper;
        this.invitationMapper = invitationMapper;
        this.passwordEncoder = passwordEncoder;
        this.authApplicationService = authApplicationService;
        this.eventPublisher = eventPublisher;
    }

    @Override
    public List<UserView> listUsers() {
        LambdaQueryWrapper<UserAccountEntity> wrapper = new LambdaQueryWrapper<UserAccountEntity>()
            .orderByAsc(UserAccountEntity::getUsername);
        // 用户列表是本阶段唯一让「个人级」真正生效的表：归属人列就是账号主键
        applyDataScope(wrapper);
        return toViews(userAccountMapper.selectList(wrapper));
    }

    @Override
    public List<UserScopeTreeNode> scopeTree() {
        AuthenticatedUser current = AuthContext.requireUser();
        // 可见范围与组织架构页同口径（INSTITUTION_TREE_GUARD）：平台管理员全量，
        // 其他账号只看自己所在机构节点及其子树（org_path 前缀）
        List<InstitutionEntity> institutions;
        if (isPlatformAdmin(current)) {
            institutions = institutionMapper.selectList(new LambdaQueryWrapper<InstitutionEntity>()
                .orderByAsc(InstitutionEntity::getSortNo)
                .orderByAsc(InstitutionEntity::getOrgCode));
        } else {
            if (current.orgId() == null) {
                return List.of();
            }
            InstitutionEntity self = institutionMapper.selectById(current.orgId());
            if (self == null || Boolean.TRUE.equals(self.getDeleted())) {
                return List.of();
            }
            String selfPath = self.getOrgPath();
            LambdaQueryWrapper<InstitutionEntity> wrapper = new LambdaQueryWrapper<InstitutionEntity>()
                .orderByAsc(InstitutionEntity::getSortNo)
                .orderByAsc(InstitutionEntity::getOrgCode);
            if (selfPath == null || selfPath.isBlank()) {
                // 存量行路径缺失时兜底只返回自己一行，避免 likeRight(null) 放宽成全表
                wrapper.eq(InstitutionEntity::getId, current.orgId());
            } else {
                wrapper.likeRight(InstitutionEntity::getOrgPath, selfPath);
            }
            institutions = institutionMapper.selectList(wrapper);
        }

        List<DepartmentEntity> departments = departmentMapper.selectList(
            new LambdaQueryWrapper<DepartmentEntity>()
                .orderByAsc(DepartmentEntity::getDeptLevel)
                .orderByAsc(DepartmentEntity::getSortNo)
                .orderByAsc(DepartmentEntity::getDeptCode));

        // 部门按 institutionId 分桶挂到组织节点下；挂在不可见机构上的部门自然不进树
        Map<Long, List<DepartmentEntity>> byInstitution = departments.stream()
            .filter(dept -> dept.getInstitutionId() != null)
            .collect(Collectors.groupingBy(DepartmentEntity::getInstitutionId));

        List<UserScopeTreeNode> nodes = new ArrayList<>();
        for (InstitutionEntity institution : institutions) {
            String instKey = UserScopeTreeNode.institutionKey(institution.getId());
            String institutionId = String.valueOf(institution.getId());
            nodes.add(new UserScopeTreeNode(instKey, null,
                institutionDisplayName(institution), UserScopeTreeNode.TYPE_INSTITUTION,
                institutionId));
            for (DepartmentEntity dept : byInstitution.getOrDefault(institution.getId(), List.of())) {
                nodes.add(new UserScopeTreeNode(UserScopeTreeNode.departmentKey(dept.getId()),
                    instKey, departmentDisplayName(dept), UserScopeTreeNode.TYPE_DEPARTMENT,
                    institutionId));
            }
            nodes.add(new UserScopeTreeNode(
                UserScopeTreeNode.unassignedKey(institution.getId()), instKey,
                "未分配部门", UserScopeTreeNode.TYPE_UNASSIGNED, institutionId));
        }
        return nodes;
    }

    private boolean isPlatformAdmin(AuthenticatedUser user) {
        return user.roles() != null && user.roles().contains(PLATFORM_ADMIN_ROLE);
    }

    private String institutionDisplayName(InstitutionEntity institution) {
        if (institution.getOrgName() != null && !institution.getOrgName().isBlank()) {
            return institution.getOrgName();
        }
        if (institution.getShortName() != null && !institution.getShortName().isBlank()) {
            return institution.getShortName();
        }
        return institution.getOrgCode() != null && !institution.getOrgCode().isBlank()
            ? institution.getOrgCode()
            : "机构 #" + institution.getId();
    }

    private String departmentDisplayName(DepartmentEntity department) {
        if (department.getDeptName() != null && !department.getDeptName().isBlank()) {
            return department.getDeptName();
        }
        return department.getDeptCode() != null && !department.getDeptCode().isBlank()
            ? department.getDeptCode()
            : "部门 #" + department.getId();
    }

    @Override
    public PageResult<UserView> pageUsers(UserPageQuery query) {
        QueryWrapper<UserAccountEntity> wrapper = QUERY.newWrapper();
        // 关键字候选字段由实体 keyword=true 声明，列表配置只能在其中收窄
        QUERY.applyKeyword(wrapper, query.getKeyword(), query.getKeywordFields());
        String status = normalize(query.getStatus());
        if (status != null && !status.isBlank()) {
            wrapper.eq(QUERY.column("status"), status);
        }
        if (query.getInstitutionId() != null) {
            // 显式筛选只允许落在自己的数据范围里；范围外的机构直接 403，而不是静默返回空表
            OrgScopeGuard.assertFilterable(query.getInstitutionId(), "用户");
            wrapper.eq(QUERY.column("institutionId"), query.getInstitutionId());
        }
        if (!applyScopeKey(wrapper, query.getScopeKey())) {
            applyDepartmentFilter(wrapper, query);
        }
        String registerSource = normalize(query.getRegisterSource());
        if (registerSource != null && !registerSource.isBlank()) {
            wrapper.eq(QUERY.column("registerSource"), registerSource.toUpperCase());
        }
        QUERY.apply(wrapper, query);
        applyDataScope(wrapper);

        Page<UserAccountEntity> page = userAccountMapper.selectPage(
            query.toPage(), wrapper);
        return PageResult.of(page, toViews(page.getRecords()));
    }

    /**
     * 左树部门节点的筛选口径。
     *
     * <p>「未分配部门」是独立节点,只看 {@code department_id IS NULL};选了具体部门则含下级部门
     * (按 {@code dept_path} 前缀展开)——点父部门要能看到挂在子部门的账号,否则部门树形同虚设。</p>
     *
     * <p>部门子树与组织/部门范围在 SQL 里求交:选了范围外的部门只会得到空结果,失败方向是收紧,
     * 不需要像机构那样前置 403。子树片段只拼服务端解析出的 {@code Long},不存在注入面。</p>
     */
    private void applyDepartmentFilter(QueryWrapper<UserAccountEntity> wrapper, UserPageQuery query) {
        if (Boolean.TRUE.equals(query.getUnassignedDepartment())) {
            wrapper.isNull(QUERY.column("departmentId"));
            return;
        }
        if (query.getDepartmentId() != null) {
            wrapper.inSql(QUERY.column("departmentId"),
                TenantTreeSql.departmentSubtreeSql(query.getDepartmentId()));
        }
    }

    /**
     * 左树复合节点键的解析口径（scope-tree 端点的选中节点原样回传）。
     *
     * <p>inst:{id} 与 unassigned:{id} 先按机构收窄再叠加部门条件——范围外的机构直接 403，
     * 与平铺 institutionId 参数同口径；dept:{id} 沿用部门子树语义（含下级部门，按
     * dept_path 前缀展开），选了范围外的部门只会得到空结果，失败方向是收紧。
     * 返回 false 表示 scopeKey 为空或格式不识别，回落到平铺参数的部门筛选；
     * 键格式错乱（前缀认识、ID 解析失败）按中文 400 处理，避免静默放大成全量。</p>
     */
    private boolean applyScopeKey(QueryWrapper<UserAccountEntity> wrapper, String scopeKey) {
        String key = normalize(scopeKey);
        if (key == null || key.isBlank()) {
            return false;
        }
        if (key.startsWith("inst:")) {
            Long institutionId = parseScopeId(key.substring("inst:".length()), key);
            OrgScopeGuard.assertFilterable(institutionId, "用户");
            wrapper.eq(QUERY.column("institutionId"), institutionId);
            return true;
        }
        if (key.startsWith("unassigned:")) {
            Long institutionId = parseScopeId(key.substring("unassigned:".length()), key);
            OrgScopeGuard.assertFilterable(institutionId, "用户");
            wrapper.eq(QUERY.column("institutionId"), institutionId);
            wrapper.isNull(QUERY.column("departmentId"));
            return true;
        }
        if (key.startsWith("dept:")) {
            Long departmentId = parseScopeId(key.substring("dept:".length()), key);
            DepartmentEntity department = departmentMapper.selectById(departmentId);
            if (department == null || Boolean.TRUE.equals(department.getDeleted())) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "部门不存在：" + departmentId);
            }
            wrapper.inSql(QUERY.column("departmentId"),
                TenantTreeSql.departmentSubtreeSql(departmentId));
            return true;
        }
        return false;
    }

    private Long parseScopeId(String raw, String fullKey) {
        try {
            Long value = Long.valueOf(raw.trim());
            if (value <= 0) {
                throw new NumberFormatException();
            }
            return value;
        } catch (NumberFormatException exception) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "左树节点键格式无效：" + fullKey);
        }
    }

    private void applyDataScope(LambdaQueryWrapper<UserAccountEntity> wrapper) {
        OrgScopeGuard.apply(wrapper, UserAccountEntity::getInstitutionId);
        if (DepartmentScopeGuard.assignment() != null) {
            DepartmentScopeGuard.apply(wrapper,
                UserAccountEntity::getInstitutionId,
                UserAccountEntity::getDepartmentId,
                UserAccountEntity::getId);
        }
    }

    private void applyDataScope(QueryWrapper<UserAccountEntity> wrapper) {
        OrgScopeGuard.apply(wrapper, QUERY.column("institutionId"));
        if (DepartmentScopeGuard.assignment() != null) {
            DepartmentScopeGuard.apply(wrapper,
                QUERY.column("institutionId"),
                QUERY.column("departmentId"),
                QUERY.column("id"));
        }
    }

    @Override
    @Transactional
    public UserView createUser(UserCreateRequest request) {
        Long institutionId = request.institutionId();
        assertInstitutionExists(institutionId);
        assertDepartmentBelongsTo(institutionId, request.departmentId());
        assertUniqueUsername(normalize(request.username()));

        UserAccountEntity entity = new UserAccountEntity();
        entity.setInstitutionId(institutionId);
        entity.setDepartmentId(request.departmentId());
        entity.setUsername(normalize(request.username()));
        entity.setPasswordHash(passwordEncoder.encode(initialPassword(request.initialPassword())));
        entity.setDisplayName(normalize(request.displayName()));
        String phone = normalize(request.phone());
        // 列表掩码回填时保留原手机号，避免把 138****5678 写进库
        if (!DataMasking.isMasked(phone)) {
            entity.setPhone(phone);
        }
        entity.setStatus(CommonStatus.requireValidOrDefault("用户状态", request.status()));
        entity.setPasswordResetRequired(Boolean.TRUE);
        entity.setForceChangePassword(Boolean.TRUE);
        entity.setRemark(request.remark());
        entity.setDeleted(Boolean.FALSE);
        try {
            userAccountMapper.insert(entity);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "用户名已存在：" + entity.getUsername());
        }
        return toView(entity);
    }

    @Override
    @Transactional
    public UserView updateUser(Long id, UserUpdateRequest request) {
        UserAccountEntity entity = requireUser(id);
        assertInstitutionExists(request.institutionId());
        assertDepartmentBelongsTo(request.institutionId(), request.departmentId());

        String oldStatus = entity.getStatus();

        entity.setInstitutionId(request.institutionId());
        entity.setDepartmentId(request.departmentId());
        entity.setDisplayName(normalize(request.displayName()));
        entity.setPhone(normalize(request.phone()));
        entity.setStatus(CommonStatus.requireValidIfPresent("用户状态", request.status()));
        entity.setRemark(request.remark());
        userAccountMapper.updateById(entity);

        if (CommonStatus.ACTIVE.equals(oldStatus) && !CommonStatus.ACTIVE.equals(entity.getStatus())) {
            authApplicationService.invalidateUserSessions(id);
        }

        return toView(entity);
    }

    @Override
    @Transactional
    public UserView updateUserStatus(Long id, UserStatusUpdateRequest request) {
        AuthenticatedUser current = AuthContext.requireUser();
        UserAccountEntity entity = requireUser(id);
        // 启停虽不像注销那样不可逆，但也属于账号管理写操作，机构比对与注销同口径：
        // 非平台管理员只能动本机构的账号，不能拿 id 直改他机构
        assertSameInstitutionUnlessPlatformAdmin(current, entity);

        String target = CommonStatus.requireValidIfPresent("用户状态", request.status());
        if (target == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "状态不能为空");
        }
        String oldStatus = entity.getStatus();
        if (!target.equals(oldStatus)) {
            entity.setStatus(target);
            userAccountMapper.updateById(entity);
            if (CommonStatus.ACTIVE.equals(oldStatus)) {
                // 启用→停用必须踢会话：权限快照在 JWT 里，不清则停用账号在令牌过期前还能用
                authApplicationService.invalidateUserSessions(id);
            }
        }
        return toView(entity);
    }

    @Override
    @Transactional
    public ResetPasswordResponse resetPassword(Long id) {
        UserAccountEntity entity = requireUser(id);
        entity.setPasswordHash(passwordEncoder.encode(DEFAULT_INITIAL_PASSWORD));
        entity.setPasswordResetRequired(Boolean.TRUE);
        entity.setForceChangePassword(Boolean.TRUE);
        entity.setPasswordUpdatedAt(null);
        userAccountMapper.updateById(entity);

        authApplicationService.invalidateUserSessions(id);

        return new ResetPasswordResponse(entity.getId(), DEFAULT_INITIAL_PASSWORD, Boolean.TRUE);
    }

    @Override
    @Transactional
    public UserView updateRoles(Long id, UserRoleUpdateRequest request) {
        UserAccountEntity user = requireUser(id);
        Set<Long> roleIds = new LinkedHashSet<>(request.roleIds() == null ? List.of() : request.roleIds());
        validateRoles(roleIds);

        userRoleRelMapper.physicalDeleteByUserId(id);
        for (Long roleId : roleIds) {
            UserRoleRelEntity relation = new UserRoleRelEntity();
            relation.setUserId(id);
            relation.setRoleId(roleId);
            relation.setDeleted(Boolean.FALSE);
            userRoleRelMapper.insert(relation);
        }
        // 角色快照写进了 JWT，改完必须让该用户重新登录，否则旧权限在令牌过期前继续可用
        authApplicationService.invalidateUserSessions(id);
        return toView(user);
    }

    @Override
    @Transactional
    public void deregisterUser(Long id) {
        AuthenticatedUser current = AuthContext.requireUser();
        UserAccountEntity entity = requireUser(id);

        if (Objects.equals(current.userId(), id)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "不能注销当前登录的账号");
        }
        assertSameInstitutionUnlessPlatformAdmin(current, entity);
        if (CommonStatus.ACTIVE.equals(entity.getStatus())) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "账号「" + entity.getUsername() + "」还在启用中，请先停用再注销");
        }
        assertNotLastActivePlatformAdmin(entity);

        // 先清会话再删行:账号行没了,残留会话里的权限快照就没人能复核了
        authApplicationService.invalidateUserSessions(id);
        // 激活码绑定的是这个账号,FK 指向 sys_user_account,不先清掉删账号会被 1451 挡住
        invitationMapper.physicalDeleteByUserId(id);
        userRoleRelMapper.physicalDeleteByUserId(id);
        // 业务域(学员/教师档案归属、校区偏好)由各自监听器清理;第三方身份绑定由底座监听器清理。
        // 同事务、任一失败整体回滚，且必须发生在物理删账号之前
        eventPublisher.publishEvent(new UserAccountDeregisteredEvent(id));
        // 物理删而非逻辑删:username 唯一键含 deleted,软删行会永久占住这个账号名
        userAccountMapper.physicalDeleteById(id);
    }

    /**
     * 机构比对:注销是最不可逆的写操作,非平台管理员只能动本机构的账号。
     * 平台管理员保持现状跨机构操作(用户管理页目前只对平台角色开放)。
     */
    private void assertSameInstitutionUnlessPlatformAdmin(AuthenticatedUser current, UserAccountEntity target) {
        if (current.roles() != null && current.roles().contains(PLATFORM_ADMIN_ROLE)) {
            return;
        }
        if (!Objects.equals(current.orgId(), target.getInstitutionId())) {
            throw new BusinessException(ResultCode.FORBIDDEN, "只能注销本机构的账号");
        }
    }

    /** 挡住"注销掉最后一个能管系统的人"——系统会没人能进用户管理页，只能进数据库改。 */
    private void assertNotLastActivePlatformAdmin(UserAccountEntity target) {
        RoleEntity platformRole = roleMapper.selectOne(new LambdaQueryWrapper<RoleEntity>()
            .eq(RoleEntity::getRoleCode, PLATFORM_ADMIN_ROLE));
        if (platformRole == null) {
            return;
        }
        Long holds = userRoleRelMapper.selectCount(new LambdaQueryWrapper<UserRoleRelEntity>()
            .eq(UserRoleRelEntity::getUserId, target.getId())
            .eq(UserRoleRelEntity::getRoleId, platformRole.getId()));
        if (holds == null || holds == 0) {
            return;
        }
        List<Long> otherUserIds = userRoleRelMapper.selectList(new LambdaQueryWrapper<UserRoleRelEntity>()
                .eq(UserRoleRelEntity::getRoleId, platformRole.getId())
                .ne(UserRoleRelEntity::getUserId, target.getId()))
            .stream()
            .map(UserRoleRelEntity::getUserId)
            .toList();
        Long activeOthers = otherUserIds.isEmpty() ? 0L : userAccountMapper.selectCount(
            new LambdaQueryWrapper<UserAccountEntity>()
                .in(UserAccountEntity::getId, otherUserIds)
                .eq(UserAccountEntity::getStatus, CommonStatus.ACTIVE));
        if (activeOthers == null || activeOthers == 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "该账号是最后一个可用的平台管理员，注销后将无人能管理系统，请先给其他账号分配平台管理员角色");
        }
    }

    private UserView toView(UserAccountEntity entity) {
        List<UserRoleRelEntity> relations = userRoleRelMapper.selectList(new LambdaQueryWrapper<UserRoleRelEntity>()
            .eq(UserRoleRelEntity::getUserId, entity.getId()));
        List<Long> roleIds = relations.stream()
            .map(UserRoleRelEntity::getRoleId)
            .toList();
        List<RoleEntity> roles = roleIds.isEmpty() ? List.of() : roleMapper.selectBatchIds(roleIds);
        List<String> roleCodes = roles.stream()
            .map(RoleEntity::getRoleCode)
            .toList();
        List<String> roleNames = roles.stream()
            .map(RoleEntity::getRoleName)
            .toList();
        return toView(entity, roleIds, roleCodes, roleNames, departmentName(entity.getDepartmentId()));
    }

    /**
     * 批量组装用户视图:两次查询取回页内全部用户的角色关联与角色编码,
     * 避免逐用户查询角色的 N+1 问题;list 与 page 共用。
     */
    private List<UserView> toViews(List<UserAccountEntity> entities) {
        if (entities.isEmpty()) {
            return List.of();
        }
        List<Long> userIds = entities.stream().map(UserAccountEntity::getId).toList();
        Map<Long, List<Long>> roleIdsByUser = userRoleRelMapper.selectList(new LambdaQueryWrapper<UserRoleRelEntity>()
                .in(UserRoleRelEntity::getUserId, userIds))
            .stream()
            .collect(Collectors.groupingBy(UserRoleRelEntity::getUserId,
                Collectors.mapping(UserRoleRelEntity::getRoleId, Collectors.toList())));
        Set<Long> allRoleIds = roleIdsByUser.values().stream()
            .flatMap(List::stream)
            .collect(Collectors.toSet());
        Map<Long, String> roleCodeById = allRoleIds.isEmpty() ? Map.of()
            : roleMapper.selectBatchIds(allRoleIds).stream()
                .collect(Collectors.toMap(RoleEntity::getId, RoleEntity::getRoleCode, (left, right) -> left));
        Map<Long, String> roleNameById = allRoleIds.isEmpty() ? Map.of()
            : roleMapper.selectBatchIds(allRoleIds).stream()
                .collect(Collectors.toMap(RoleEntity::getId, RoleEntity::getRoleName, (left, right) -> left));
        // 部门名一次批量取回，同样避免逐用户查询
        Set<Long> departmentIds = entities.stream()
            .map(UserAccountEntity::getDepartmentId)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());
        Map<Long, String> departmentNameById = departmentIds.isEmpty() ? Map.of()
            : departmentMapper.selectBatchIds(departmentIds).stream()
                .collect(Collectors.toMap(DepartmentEntity::getId, DepartmentEntity::getDeptName, (left, right) -> left));
        return entities.stream()
            .map(entity -> {
                List<Long> roleIds = roleIdsByUser.getOrDefault(entity.getId(), List.of());
                List<String> roleCodes = roleIds.stream()
                    .map(roleCodeById::get)
                    .filter(Objects::nonNull)
                    .toList();
                List<String> roleNames = roleIds.stream()
                    .map(roleNameById::get)
                    .filter(Objects::nonNull)
                    .toList();
                // 未挂部门的用户 departmentId 为 null，而 Map.of() 的 get(null) 会直接抛 NPE，
                // 必须先判空再取值
                Long departmentId = entity.getDepartmentId();
                return toView(entity, roleIds, roleCodes, roleNames,
                    departmentId == null ? null : departmentNameById.get(departmentId));
            })
            .toList();
    }

    private UserView toView(UserAccountEntity entity, List<Long> roleIds, List<String> roleCodes,
                            List<String> roleNames, String departmentName) {
        return new UserView(
            entity.getId(),
            entity.getInstitutionId(),
            entity.getDepartmentId(),
            entity.getUsername(),
            entity.getDisplayName(),
            entity.getPhone(),
            entity.getStatus(),
            entity.getPasswordResetRequired(),
            entity.getLastLoginAt(),
            entity.getRemark(),
            roleIds,
            roleCodes,
            roleNames,
            departmentName,
            entity.getRegisterSource()
        );
    }

    /** 单个用户的部门名；未挂部门返回 null */
    private String departmentName(Long departmentId) {
        if (departmentId == null) {
            return null;
        }
        DepartmentEntity department = departmentMapper.selectById(departmentId);
        return department == null ? null : department.getDeptName();
    }

    private UserAccountEntity requireUser(Long id) {
        UserAccountEntity entity = userAccountMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "用户不存在：" + id);
        }
        return entity;
    }

    private void assertUniqueUsername(String username) {
        Long count = userAccountMapper.selectCount(new LambdaQueryWrapper<UserAccountEntity>()
            .eq(UserAccountEntity::getUsername, username));
        if (count != null && count > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "用户名已存在：" + username);
        }
    }

    private void assertInstitutionExists(Long institutionId) {
        InstitutionEntity institution = institutionMapper.selectById(institutionId);
        if (institution == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "机构不存在：" + institutionId);
        }
    }

    /** 用户的部门必须属于用户所在机构，避免跨机构挂部门。 */
    private void assertDepartmentBelongsTo(Long institutionId, Long departmentId) {
        if (departmentId == null) {
            return;
        }
        DepartmentEntity department = departmentMapper.selectById(departmentId);
        if (department == null || Boolean.TRUE.equals(department.getDeleted())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "部门不存在：" + departmentId);
        }
        if (!Objects.equals(department.getInstitutionId(), institutionId)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "部门不属于该机构：" + departmentId);
        }
    }

    private void validateRoles(Set<Long> roleIds) {
        if (roleIds.isEmpty()) {
            return;
        }
        List<RoleEntity> roles = roleMapper.selectBatchIds(roleIds);
        if (roles.size() != roleIds.size()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "部分角色不存在");
        }
    }

    private String initialPassword(String requestedPassword) {
        String normalized = normalize(requestedPassword);
        return normalized == null || normalized.isBlank() ? DEFAULT_INITIAL_PASSWORD : normalized;
    }

    private String normalize(String value) {
        return value == null ? null : value.trim();
    }
}
