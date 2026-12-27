package com.cornerstone.core.tenant.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.auth.context.AuthContext;
import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.status.CommonStatus;
import com.cornerstone.core.tenant.domain.DepartmentEntity;
import com.cornerstone.core.tenant.domain.InstitutionEntity;
import com.cornerstone.core.tenant.dto.DepartmentCreateRequest;
import com.cornerstone.core.tenant.dto.DepartmentLeaderOptionView;
import com.cornerstone.core.tenant.dto.DepartmentTreeNodeView;
import com.cornerstone.core.tenant.dto.DepartmentUpdateRequest;
import com.cornerstone.core.tenant.mapper.DepartmentMapper;
import com.cornerstone.core.tenant.mapper.InstitutionMapper;
import com.cornerstone.core.tenant.service.DepartmentService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DepartmentServiceImpl implements DepartmentService {

    private static final String PLATFORM_ADMIN_ROLE = "PLATFORM_ADMIN";

    private final DepartmentMapper departmentMapper;
    private final InstitutionMapper institutionMapper;

    public DepartmentServiceImpl(DepartmentMapper departmentMapper, InstitutionMapper institutionMapper) {
        this.departmentMapper = departmentMapper;
        this.institutionMapper = institutionMapper;
    }

    @Override
    public List<DepartmentTreeNodeView> listDepartmentTree(Long institutionId) {
        Long resolvedInstitutionId = resolveInstitution(institutionId);
        List<DepartmentEntity> rows = departmentMapper.selectList(
            new LambdaQueryWrapper<DepartmentEntity>()
                .eq(DepartmentEntity::getInstitutionId, resolvedInstitutionId)
                .orderByAsc(DepartmentEntity::getDeptLevel)
                .orderByAsc(DepartmentEntity::getSortNo)
                .orderByAsc(DepartmentEntity::getDeptCode));
        return buildTree(rows, loadLeaderNames(resolvedInstitutionId));
    }

    @Override
    public List<DepartmentLeaderOptionView> listLeaderOptions(Long institutionId) {
        AuthenticatedUser user = AuthContext.currentUser().orElse(null);
        boolean platformAdmin = user != null && user.roles() != null
            && user.roles().contains(PLATFORM_ADMIN_ROLE);
        // 管理员空参给全机构映射清单：选项是 ID→名字 映射，要覆盖管理员可见的全部机构行；
        // 其余场景保持与部门树一致的机构解析口径（非管理员绝不越机构）
        List<Map<String, Object>> rows = institutionId == null && platformAdmin
            ? departmentMapper.selectAllLeaderNames()
            : departmentMapper.selectLeaderNames(resolveInstitution(institutionId));
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        List<DepartmentLeaderOptionView> options = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            Long userId = toLong(row.get("userId"));
            Object rawName = row.get("displayName");
            String name = rawName == null ? null : rawName.toString();
            if (userId != null && name != null && !name.isBlank()) {
                options.add(new DepartmentLeaderOptionView(userId, name));
            }
        }
        return options;
    }

    @Override
    @Transactional
    public DepartmentEntity createDepartment(DepartmentCreateRequest request) {
        Long institutionId = resolveInstitution(request.institutionId());
        String deptCode = requireNonBlank(request.deptCode(), "部门编码");
        String deptName = requireNonBlank(request.deptName(), "部门名称");
        assertUniqueDeptCode(institutionId, deptCode, null);
        DepartmentEntity parent = resolveParent(institutionId, request.parentId());
        validateLeader(institutionId, request.leaderUserId());

        DepartmentEntity entity = new DepartmentEntity();
        entity.setInstitutionId(institutionId);
        entity.setParentId(parent == null ? null : parent.getId());
        entity.setDeptLevel(parent == null ? 1 : safeLevel(parent) + 1);
        // 雪花 id 插入时才生成，路径先留空、插入后回填
        entity.setDeptPath("");
        entity.setDeptCode(deptCode);
        entity.setDeptName(deptName);
        entity.setLeaderUserId(request.leaderUserId());
        entity.setSortNo(request.sortNo() == null ? 0 : request.sortNo());
        // 部门状态只收 启用/停用 两档：留空按启用兜底，草稿等旧值不再被写回库
        entity.setStatus(CommonStatus.requireValidOrDefault("部门状态", request.status()));
        entity.setRemark(request.remark());
        entity.setDeleted(Boolean.FALSE);
        try {
            departmentMapper.insert(entity);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "部门编码已存在：" + deptCode);
        }
        entity.setDeptPath((parent == null ? "/" : safePath(parent)) + entity.getId() + "/");
        departmentMapper.updateById(entity);
        return entity;
    }

    @Override
    @Transactional
    public DepartmentEntity updateDepartment(Long departmentId, DepartmentUpdateRequest request) {
        DepartmentEntity entity = requireDepartment(departmentId);
        assertCanAccess(entity.getInstitutionId());
        // 换所属组织只允许空部门：下级部门与在编用户都会跟着产生跨机构脏数据
        Long targetInstitutionId = entity.getInstitutionId();
        boolean institutionChanged = request.institutionId() != null
            && !Objects.equals(request.institutionId(), entity.getInstitutionId());
        if (institutionChanged) {
            targetInstitutionId = resolveInstitution(request.institutionId());
            assertInstitutionMoveAllowed(entity, targetInstitutionId);
        }
        String deptName = requireNonBlank(request.deptName(), "部门名称");
        DepartmentEntity newParent = resolveParent(targetInstitutionId, request.parentId());
        if (newParent != null && (Objects.equals(newParent.getId(), departmentId)
            || startsWith(safePath(newParent), safePath(entity)))) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "上级部门不能是自己或自己的下级");
        }
        validateLeader(targetInstitutionId, request.leaderUserId());

        String oldPath = safePath(entity);
        int oldLevel = safeLevel(entity);
        int newLevel = newParent == null ? 1 : safeLevel(newParent) + 1;
        String newPath = (newParent == null ? "/" : safePath(newParent)) + departmentId + "/";
        boolean moved = !Objects.equals(entity.getParentId(), request.parentId())
            || !Objects.equals(oldPath, newPath)
            || oldLevel != newLevel;

        entity.setInstitutionId(targetInstitutionId);
        entity.setDeptName(deptName);
        entity.setParentId(newParent == null ? null : newParent.getId());
        entity.setLeaderUserId(request.leaderUserId());
        entity.setSortNo(request.sortNo() == null ? 0 : request.sortNo());
        if (request.status() != null && !request.status().isBlank()) {
            entity.setStatus(CommonStatus.requireValidIfPresent("部门状态", request.status()));
        }
        entity.setRemark(request.remark());
        entity.setDeptLevel(newLevel);
        entity.setDeptPath(newPath);
        departmentMapper.updateById(entity);
        if (moved) {
            departmentMapper.moveDescendants(targetInstitutionId, departmentId,
                oldPath, newPath, newLevel - oldLevel);
        }
        return entity;
    }

    /**
     * 跨组织移动的前置条件：没有下级部门、没有在编用户，且目标组织下没有同编码部门。
     * 这三条都是"换过去会立刻产生不一致"的硬约束，提示里直接给出下一步动作。
     */
    private void assertInstitutionMoveAllowed(DepartmentEntity entity, Long targetInstitutionId) {
        Long children = departmentMapper.selectCount(new LambdaQueryWrapper<DepartmentEntity>()
            .eq(DepartmentEntity::getParentId, entity.getId()));
        if (children != null && children > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "部门「" + entity.getDeptName() + "」下还有 " + children
                    + " 个下级部门，不能更换所属组织，请先删除或移走下级");
        }
        if (departmentMapper.countUsersByDepartment(entity.getId()) > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "部门「" + entity.getDeptName() + "」下还有用户，不能更换所属组织，请先调整用户所属部门");
        }
        assertUniqueDeptCode(targetInstitutionId, entity.getDeptCode(), entity.getId());
    }

    @Override
    @Transactional
    public void deleteDepartment(Long departmentId) {
        DepartmentEntity entity = requireDepartment(departmentId);
        assertCanAccess(entity.getInstitutionId());
        Long children = departmentMapper.selectCount(new LambdaQueryWrapper<DepartmentEntity>()
            .eq(DepartmentEntity::getParentId, departmentId));
        if (children != null && children > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "存在下级部门，不能删除：" + entity.getDeptName());
        }
        if (departmentMapper.countUsersByDepartment(departmentId) > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "部门下还有用户，不能删除：" + entity.getDeptName());
        }
        // 物理删除：唯一键 (institution_id, dept_code, deleted) 只容一条墓碑，逻辑删会让同编码
        // 既查不到又建不回来；本表外键指向 sys_institution，墓碑还会一直挡住父组织的删除。
        // 下级部门与在编用户已在上方挡净，此时外键面为空，不会触发 1451。
        int removed = departmentMapper.physicalDeleteById(departmentId);
        if (removed == 0) {
            throw new BusinessException(ResultCode.NOT_FOUND, "部门不存在：" + departmentId);
        }
    }

    /**
     * 负责人 id → 展示名。一条批量查询覆盖本机构所有部门负责人，
     * 避免逐行反查用户（树节点通常几十条，N+1 会放大成几十次查询）。
     * 查不到的负责人由 {@link #leaderLabel} 回退成「用户 #{id}」。
     */
    private Map<Long, String> loadLeaderNames(Long institutionId) {
        Map<Long, String> leaderNames = new LinkedHashMap<>();
        List<Map<String, Object>> rows = departmentMapper.selectLeaderNames(institutionId);
        if (rows == null) {
            return leaderNames;
        }
        for (Map<String, Object> row : rows) {
            Long userId = toLong(row.get("userId"));
            Object rawName = row.get("displayName");
            String name = rawName == null ? null : rawName.toString();
            if (userId != null && name != null && !name.isBlank()) {
                leaderNames.put(userId, name);
            }
        }
        return leaderNames;
    }

    private static Long toLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String text && !text.isBlank()) {
            try {
                return Long.valueOf(text.trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private List<DepartmentTreeNodeView> buildTree(List<DepartmentEntity> rows,
                                                   Map<Long, String> leaderNames) {
        Map<Long, DepartmentTreeNodeView> nodeById = new LinkedHashMap<>();
        for (DepartmentEntity row : rows) {
            nodeById.put(row.getId(), new DepartmentTreeNodeView(
                row.getId(),
                row.getInstitutionId(),
                row.getParentId(),
                row.getDeptCode(),
                row.getDeptName(),
                row.getDeptPath(),
                row.getDeptLevel(),
                row.getLeaderUserId(),
                leaderLabel(row.getLeaderUserId(), leaderNames),
                row.getSortNo(),
                row.getStatus(),
                row.getRemark(),
                new ArrayList<>()
            ));
        }
        List<DepartmentTreeNodeView> roots = new ArrayList<>();
        for (DepartmentEntity row : rows) {
            DepartmentTreeNodeView node = nodeById.get(row.getId());
            DepartmentTreeNodeView parent = row.getParentId() == null ? null : nodeById.get(row.getParentId());
            if (parent == null) {
                roots.add(node);
            } else {
                parent.children().add(node);
            }
        }
        sortNodes(roots);
        return roots;
    }

    /**
     * 负责人展示名：优先用批量查到的 displayName/username；
     * 负责人 id 存在但账号已被删除（或不属于本机构）时保留旧页面口径「用户 #{id}」，
     * 不把雪花 id 直接摊给使用者。未指定负责人返回 null，由列表列配置的 emptyText 兜底。
     */
    private static String leaderLabel(Long leaderUserId, Map<Long, String> leaderNames) {
        if (leaderUserId == null) {
            return null;
        }
        String name = leaderNames.get(leaderUserId);
        return name == null || name.isBlank() ? "用户 #" + leaderUserId : name;
    }

    private void sortNodes(List<DepartmentTreeNodeView> nodes) {
        nodes.sort(Comparator
            .comparingInt((DepartmentTreeNodeView node) -> node.sortNo() == null ? 0 : node.sortNo())
            .thenComparing(node -> node.deptCode() == null ? "" : node.deptCode()));
        for (DepartmentTreeNodeView node : nodes) {
            sortNodes(node.children());
        }
    }

    private DepartmentEntity requireDepartment(Long departmentId) {
        DepartmentEntity entity = departmentMapper.selectById(departmentId);
        if (entity == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "部门不存在：" + departmentId);
        }
        return entity;
    }

    private DepartmentEntity resolveParent(Long institutionId, Long parentId) {
        if (parentId == null) {
            return null;
        }
        DepartmentEntity parent = departmentMapper.selectById(parentId);
        if (parent == null || Boolean.TRUE.equals(parent.getDeleted())) {
            throw new BusinessException(ResultCode.NOT_FOUND, "上级部门不存在：" + parentId);
        }
        if (!Objects.equals(parent.getInstitutionId(), institutionId)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "上级部门必须属于同一机构");
        }
        return parent;
    }

    private void assertUniqueDeptCode(Long institutionId, String deptCode, Long excludeId) {
        LambdaQueryWrapper<DepartmentEntity> wrapper = new LambdaQueryWrapper<DepartmentEntity>()
            .eq(DepartmentEntity::getInstitutionId, institutionId)
            .eq(DepartmentEntity::getDeptCode, deptCode);
        if (excludeId != null) {
            wrapper.ne(DepartmentEntity::getId, excludeId);
        }
        Long count = departmentMapper.selectCount(wrapper);
        if (count != null && count > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "部门编码已存在：" + deptCode);
        }
    }

    private void validateLeader(Long institutionId, Long leaderUserId) {
        if (leaderUserId == null) {
            return;
        }
        if (departmentMapper.countUserInInstitution(leaderUserId, institutionId) == 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "负责人不存在或不属于当前机构：" + leaderUserId);
        }
    }

    /**
     * 机构口径：null = 登录机构；普通账号只能操作自己机构；平台管理员可指定任意已存在机构。
     */
    private Long resolveInstitution(Long requestedInstitutionId) {
        AuthenticatedUser user = AuthContext.currentUser().orElse(null);
        if (user == null) {
            // 纯 Mockito 单测直接 new Service；生产请求一定带登录态
            return requestedInstitutionId;
        }
        Long current = user.orgId();
        if (requestedInstitutionId == null) {
            if (current == null) {
                throw new BusinessException(ResultCode.FORBIDDEN, "当前登录账号未归属任何机构，无法维护部门");
            }
            return current;
        }
        if (Objects.equals(requestedInstitutionId, current) || isPlatformAdmin(user)) {
            InstitutionEntity institution = institutionMapper.selectById(requestedInstitutionId);
            if (institution == null) {
                throw new BusinessException(ResultCode.NOT_FOUND, "机构不存在：" + requestedInstitutionId);
            }
            return requestedInstitutionId;
        }
        throw new BusinessException(ResultCode.FORBIDDEN, "无权维护其他机构的部门");
    }

    private void assertCanAccess(Long institutionId) {
        AuthenticatedUser user = AuthContext.currentUser().orElse(null);
        if (user == null || isPlatformAdmin(user) || Objects.equals(user.orgId(), institutionId)) {
            return;
        }
        throw new BusinessException(ResultCode.FORBIDDEN, "无权维护其他机构的部门");
    }

    private static boolean isPlatformAdmin(AuthenticatedUser user) {
        return user.roles() != null && user.roles().contains(PLATFORM_ADMIN_ROLE);
    }

    private String requireNonBlank(String value, String fieldName) {
        String normalized = value == null ? null : value.trim();
        if (normalized == null || normalized.isBlank()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, fieldName + "不能为空");
        }
        return normalized;
    }

    private static int safeLevel(DepartmentEntity entity) {
        return entity.getDeptLevel() == null || entity.getDeptLevel() < 1 ? 1 : entity.getDeptLevel();
    }

    private static String safePath(DepartmentEntity entity) {
        String path = entity.getDeptPath();
        if (path == null || path.isBlank()) {
            return "/" + entity.getId() + "/";
        }
        return path;
    }

    private static boolean startsWith(String value, String prefix) {
        return value != null && prefix != null && !prefix.isBlank() && value.startsWith(prefix);
    }
}
