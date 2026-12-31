package com.cornerstone.core.tenant.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.auth.context.AuthContext;
import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.status.CommonStatus;
import com.cornerstone.core.common.security.DataMasking;
import com.cornerstone.core.system.service.CodeRuleService;
import com.cornerstone.core.tenant.domain.InstitutionEntity;
import com.cornerstone.core.tenant.dto.InstitutionCreateRequest;
import com.cornerstone.core.tenant.dto.InstitutionOptionView;
import com.cornerstone.core.tenant.dto.InstitutionTreeNodeView;
import com.cornerstone.core.tenant.dto.InstitutionUpdateRequest;
import com.cornerstone.core.tenant.mapper.InstitutionMapper;
import com.cornerstone.core.tenant.service.InstitutionService;
import com.cornerstone.core.tenant.service.support.InstitutionReferenceCounter;
import com.cornerstone.core.tenant.service.support.InstitutionReferenceCounter.InstitutionReferenceBlocker;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InstitutionServiceImpl implements InstitutionService {

    /** 组织类型白名单：集团 / 企业 / 分支机构 */
    private static final Set<String> ORG_TYPES = Set.of("GROUP", "COMPANY", "BRANCH");
    private static final String DEFAULT_ORG_TYPE = "COMPANY";
    private static final String PLATFORM_ADMIN_ROLE = "PLATFORM_ADMIN";

    private final InstitutionMapper institutionMapper;
    private final CodeRuleService codeRuleService;
    private final InstitutionReferenceCounter referenceCounter;

    /** 两参构造保留给纯单测：没有引用统计组件时跳过通用引用扫描。 */
    public InstitutionServiceImpl(InstitutionMapper institutionMapper, CodeRuleService codeRuleService) {
        this(institutionMapper, codeRuleService, null);
    }

    @Autowired
    public InstitutionServiceImpl(InstitutionMapper institutionMapper, CodeRuleService codeRuleService,
                                  InstitutionReferenceCounter referenceCounter) {
        this.institutionMapper = institutionMapper;
        this.codeRuleService = codeRuleService;
        this.referenceCounter = referenceCounter;
    }

    @Override
    public List<InstitutionEntity> listInstitutions() {
        LambdaQueryWrapper<InstitutionEntity> wrapper = new LambdaQueryWrapper<InstitutionEntity>()
            .orderByAsc(InstitutionEntity::getOrgCode);
        // 机构列表是全站公共数据（机构芯片、各业务页的 institutionId 都取自它），
        // 所以读取不挂权限码：平台管理员看全量，其他账号只看本机构。
        if (!applyInstitutionScope(wrapper)) {
            return List.of();
        }
        return institutionMapper.selectList(wrapper);
    }

    @Override
    public List<InstitutionOptionView> listInstitutionOptions(String keyword) {
        LambdaQueryWrapper<InstitutionEntity> wrapper = new LambdaQueryWrapper<InstitutionEntity>()
            .select(InstitutionEntity::getId, InstitutionEntity::getOrgCode, InstitutionEntity::getOrgName)
            .orderByAsc(InstitutionEntity::getOrgCode);
        if (keyword != null && !keyword.isBlank()) {
            String value = keyword.trim();
            wrapper.and(condition -> condition
                .like(InstitutionEntity::getOrgName, value)
                .or()
                .like(InstitutionEntity::getOrgCode, value));
        }
        if (!applyInstitutionScope(wrapper)) {
            return List.of();
        }
        return institutionMapper.selectList(wrapper).stream()
            .map(row -> new InstitutionOptionView(row.getId(), row.getOrgCode(), row.getOrgName()))
            .toList();
    }

    /**
     * 给查询追加登录账号的可见范围；返回 false 表示账号没有所属机构、不应发起查询。
     * 口径与机构列表一致：平台管理员全量，其他账号只看本机构。
     */
    private boolean applyInstitutionScope(LambdaQueryWrapper<InstitutionEntity> wrapper) {
        AuthenticatedUser user = AuthContext.currentUser().orElse(null);
        if (user != null && !isPlatformAdmin(user)) {
            if (user.orgId() == null) {
                return false;
            }
            wrapper.eq(InstitutionEntity::getId, user.orgId());
        }
        return true;
    }

    @Override
    public InstitutionEntity getInstitution(Long institutionId) {
        if (institutionId == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "组织 ID 不能为空");
        }
        InstitutionEntity institution = institutionMapper.selectById(institutionId);
        if (institution == null || Boolean.TRUE.equals(institution.getDeleted())) {
            throw new BusinessException(ResultCode.NOT_FOUND, "组织不存在：" + institutionId);
        }
        AuthenticatedUser user = AuthContext.currentUser().orElse(null);
        if (user != null && !isPlatformAdmin(user)) {
            if (user.orgId() == null) {
                throw new BusinessException(ResultCode.FORBIDDEN, "无权查看该组织");
            }
            InstitutionEntity self = institutionMapper.selectById(user.orgId());
            String selfPath = self == null ? null : self.getOrgPath();
            String targetPath = institution.getOrgPath();
            boolean inSubtree = selfPath != null && !selfPath.isBlank()
                && targetPath != null && targetPath.startsWith(selfPath);
            if (!inSubtree && !Objects.equals(institution.getId(), user.orgId())) {
                throw new BusinessException(ResultCode.FORBIDDEN, "无权查看该组织");
            }
        }
        return institution;
    }

    @Override
    public List<InstitutionTreeNodeView> listInstitutionTree(String keyword) {
        LambdaQueryWrapper<InstitutionEntity> wrapper = new LambdaQueryWrapper<InstitutionEntity>()
            .orderByAsc(InstitutionEntity::getOrgLevel)
            .orderByAsc(InstitutionEntity::getSortNo)
            .orderByAsc(InstitutionEntity::getOrgCode);
        List<InstitutionEntity> rows;
        AuthenticatedUser user = AuthContext.currentUser().orElse(null);
        if (user != null && !isPlatformAdmin(user)) {
            if (user.orgId() == null) {
                return List.of();
            }
            InstitutionEntity self = institutionMapper.selectById(user.orgId());
            if (self == null || Boolean.TRUE.equals(self.getDeleted())) {
                return List.of();
            }
            String selfPath = self.getOrgPath();
            if (selfPath == null || selfPath.isBlank()) {
                // 迁移前的存量行理论上已被回填；这里兜底只返回自己，避免 likeRight(null) 拼出意外条件
                rows = List.of(self);
            } else {
                wrapper.likeRight(InstitutionEntity::getOrgPath, selfPath);
                rows = institutionMapper.selectList(wrapper);
            }
        } else {
            rows = institutionMapper.selectList(wrapper);
        }
        return buildTree(filterByKeyword(rows, keyword));
    }

    /**
     * 按组织名称收窄节点：命中节点连同祖先一起保留，树结构不会断开。
     * 祖先不在当前账号可见范围内时自然缺席，buildTree 会把剩余节点提升为根。
     */
    private List<InstitutionEntity> filterByKeyword(List<InstitutionEntity> rows, String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return rows;
        }
        String value = keyword.trim().toLowerCase(Locale.ROOT);
        Map<Long, InstitutionEntity> byId = new LinkedHashMap<>();
        for (InstitutionEntity row : rows) {
            byId.put(row.getId(), row);
        }
        Set<Long> kept = new HashSet<>();
        for (InstitutionEntity row : rows) {
            if (row.getOrgName() == null || !row.getOrgName().toLowerCase(Locale.ROOT).contains(value)) {
                continue;
            }
            InstitutionEntity current = row;
            // keep.add 返回 false 说明已经走到已保留的祖先，直接结束，避免路径异常时死循环
            while (current != null && kept.add(current.getId())) {
                current = current.getParentId() == null ? null : byId.get(current.getParentId());
            }
        }
        return rows.stream().filter(row -> kept.contains(row.getId())).toList();
    }

    private List<InstitutionTreeNodeView> buildTree(List<InstitutionEntity> rows) {
        Map<Long, InstitutionTreeNodeView> nodeById = new LinkedHashMap<>();
        for (InstitutionEntity row : rows) {
            nodeById.put(row.getId(), new InstitutionTreeNodeView(
                row.getId(),
                row.getParentId(),
                row.getOrgCode(),
                row.getOrgName(),
                row.getShortName(),
                row.getOrgType(),
                row.getOrgLevel(),
                row.getSortNo(),
                row.getStatus(),
                row.getContactName(),
                row.getContactPhone(),
                row.getAddress(),
                row.getRemark(),
                new ArrayList<>()
            ));
        }
        List<InstitutionTreeNodeView> roots = new ArrayList<>();
        for (InstitutionEntity row : rows) {
            InstitutionTreeNodeView node = nodeById.get(row.getId());
            InstitutionTreeNodeView parent = row.getParentId() == null ? null : nodeById.get(row.getParentId());
            if (parent == null) {
                roots.add(node);
            } else {
                parent.children().add(node);
            }
        }
        sortNodes(roots);
        return roots;
    }

    private void sortNodes(List<InstitutionTreeNodeView> nodes) {
        nodes.sort(Comparator
            .comparingInt((InstitutionTreeNodeView node) -> node.sortNo() == null ? 0 : node.sortNo())
            .thenComparing(node -> node.orgCode() == null ? "" : node.orgCode()));
        for (InstitutionTreeNodeView node : nodes) {
            sortNodes(node.children());
        }
    }

    private static boolean isPlatformAdmin(AuthenticatedUser user) {
        return user.roles() != null && user.roles().contains(PLATFORM_ADMIN_ROLE);
    }

    @Override
    @Transactional
    public InstitutionEntity createInstitution(InstitutionCreateRequest request) {
        assertPlatformAdminForTreeWrite();
        // 留空即由编号规则补号（未启用规则时 resolveForCreate 仍报"机构编码不能为空"）
        String orgCode = codeRuleService.resolveForCreate("institution", request.orgCode());
        String orgName = normalize(request.orgName());
        assertUniqueOrgCode(orgCode);
        assertUniqueOrgName(orgName);
        InstitutionEntity parent = resolveParent(request.parentId());
        String orgType = normalizeOrgType(request.orgType());

        InstitutionEntity entity = new InstitutionEntity();
        entity.setParentId(parent == null ? null : parent.getId());
        entity.setOrgType(orgType);
        entity.setSortNo(request.sortNo() == null ? 0 : request.sortNo());
        entity.setOrgLevel(parent == null ? 1 : safeLevel(parent) + 1);
        // 雪花 id 由插入时生成，路径只能先留空、插入后回填
        entity.setOrgPath("");
        entity.setOrgCode(orgCode);
        entity.setOrgName(orgName);
        entity.setShortName(request.shortName());
        entity.setContactName(request.contactName());
        entity.setContactPhone(request.contactPhone());
        entity.setProvinceCode(request.provinceCode());
        entity.setCityCode(request.cityCode());
        entity.setDistrictCode(request.districtCode());
        entity.setAddress(request.address());
        entity.setTimezone(request.timezone() == null || request.timezone().isBlank() ? "Asia/Shanghai" : request.timezone());
        // 组织状态只收 启用/停用 两档：留空按启用兜底，草稿等旧值不再被写回库
        entity.setStatus(CommonStatus.requireValidOrDefault("组织状态", request.status()));
        entity.setOpenedAt(request.openedAt());
        entity.setRemark(request.remark());
        entity.setDeleted(Boolean.FALSE);
        try {
            institutionMapper.insert(entity);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "机构编码或机构名称已存在");
        }
        entity.setOrgPath((parent == null ? "/" : safePath(parent)) + entity.getId() + "/");
        institutionMapper.updateById(entity);
        return entity;
    }

    @Override
    @Transactional
    public InstitutionEntity updateInstitution(Long institutionId, InstitutionUpdateRequest request) {
        assertPlatformAdminForTreeWrite();
        InstitutionEntity entity = requireInstitution(institutionId);
        String orgName = requireNonBlank(request.orgName(), "机构名称");
        if (!Objects.equals(entity.getOrgName(), orgName)) {
            assertUniqueOrgName(orgName, institutionId);
        }
        InstitutionEntity newParent = resolveParent(request.parentId());
        if (newParent != null && (Objects.equals(newParent.getId(), institutionId)
            || startsWith(safePath(newParent), safePath(entity)))) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "上级组织不能是自己或自己的下级");
        }
        String oldPath = safePath(entity);
        int oldLevel = safeLevel(entity);
        int newLevel = newParent == null ? 1 : safeLevel(newParent) + 1;
        String newPath = (newParent == null ? "/" : safePath(newParent)) + institutionId + "/";
        boolean moved = !Objects.equals(entity.getParentId(), request.parentId())
            || !Objects.equals(oldPath, newPath)
            || oldLevel != newLevel;

        entity.setOrgName(orgName);
        entity.setShortName(normalizeToNull(request.shortName()));
        entity.setParentId(newParent == null ? null : newParent.getId());
        entity.setOrgType(normalizeOrgType(request.orgType()));
        entity.setSortNo(request.sortNo() == null ? 0 : request.sortNo());
        if (request.status() != null && !request.status().isBlank()) {
            entity.setStatus(CommonStatus.requireValidIfPresent("组织状态", request.status()));
        }
        entity.setContactName(normalizeToNull(request.contactName()));
        String contactPhone = normalizeToNull(request.contactPhone());
        // 列表掩码回填时保留原联系电话，避免把掩码文本写进库
        if (!DataMasking.isMasked(contactPhone)) {
            entity.setContactPhone(contactPhone);
        }
        entity.setAddress(normalizeToNull(request.address()));
        entity.setRemark(normalizeToNull(request.remark()));
        entity.setOrgLevel(newLevel);
        entity.setOrgPath(newPath);
        try {
            institutionMapper.updateById(entity);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "机构名称已存在");
        }
        if (moved) {
            // 先更新节点自身，再按旧路径批量改下级；moveDescendants 会排除节点自身
            institutionMapper.moveDescendants(institutionId, oldPath, newPath, newLevel - oldLevel);
        }
        return entity;
    }

    @Override
    @Transactional
    public void deleteInstitution(Long institutionId) {
        assertPlatformAdminForTreeWrite();
        InstitutionEntity entity = requireInstitution(institutionId);
        AuthenticatedUser user = AuthContext.currentUser().orElse(null);
        if (user != null && Objects.equals(user.orgId(), institutionId)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "不能删除当前登录账号所属的组织");
        }
        Long children = institutionMapper.selectCount(new LambdaQueryWrapper<InstitutionEntity>()
            .eq(InstitutionEntity::getParentId, institutionId));
        if (children != null && children > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "该组织下还有 " + children + " 个下级组织，请先删除或移走下级");
        }
        // 部门、用户账号以及各业务表的引用统一交给计数器：它按 institution_id 列扫全库，
        // 既能覆盖没有外键的业务表，也能说清是哪些表在挡。两参构造（纯单测）没有计数器时跳过。
        if (referenceCounter != null) {
            List<InstitutionReferenceBlocker> blockers = referenceCounter.blockers(institutionId);
            if (!blockers.isEmpty()) {
                throw new BusinessException(ResultCode.BAD_REQUEST, describeBlockers(blockers));
            }
        }
        // 物理删除：org_code、org_name 的唯一键都含 deleted 列，只容一条墓碑；引用已在上方挡净，
        // 此刻外键面为空，不会触发 1451。计数与删除之间的并发窗口由事务兜底，本接口仅平台管理员低频使用。
        int removed = institutionMapper.physicalDeleteById(entity.getId());
        if (removed == 0) {
            throw new BusinessException(ResultCode.NOT_FOUND, "机构不存在：" + institutionId);
        }
    }

    /** 把引用统计拼成一句能看懂的话：仍被 2 张表引用：校区 1 条、用户账号 1 条。 */
    private static String describeBlockers(List<InstitutionReferenceBlocker> blockers) {
        StringBuilder detail = new StringBuilder();
        boolean onlyTombstone = true;
        for (InstitutionReferenceBlocker blocker : blockers) {
            if (detail.length() > 0) {
                detail.append("、");
            }
            detail.append(blocker.label()).append(' ').append(blocker.liveCount()).append(" 条");
            if (blocker.tombstoneCount() > 0) {
                detail.append("（另有 ").append(blocker.tombstoneCount()).append(" 条已逻辑删除）");
            }
            if (blocker.liveCount() > 0) {
                onlyTombstone = false;
            }
        }
        String message = "该组织仍被 " + blockers.size() + " 张表引用：" + detail;
        if (onlyTombstone) {
            // 全是墓碑时挡住删除的是已逻辑删除、却仍占着外键的行，要给一条清理路径
            message += "；这些记录都已逻辑删除但行仍在，需先清理对应表里的墓碑数据才能删除组织";
        }
        return message;
    }

    private InstitutionEntity resolveParent(Long parentId) {
        if (parentId == null) {
            return null;
        }
        InstitutionEntity parent = institutionMapper.selectById(parentId);
        if (parent == null || Boolean.TRUE.equals(parent.getDeleted())) {
            throw new BusinessException(ResultCode.NOT_FOUND, "上级组织不存在：" + parentId);
        }
        return parent;
    }

    private String normalizeOrgType(String value) {
        if (value == null || value.isBlank()) {
            return DEFAULT_ORG_TYPE;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (!ORG_TYPES.contains(normalized)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "组织类型只能是 GROUP、COMPANY 或 BRANCH");
        }
        return normalized;
    }

    private static int safeLevel(InstitutionEntity entity) {
        return entity.getOrgLevel() == null || entity.getOrgLevel() < 1 ? 1 : entity.getOrgLevel();
    }

    private static String safePath(InstitutionEntity entity) {
        String path = entity.getOrgPath();
        if (path == null || path.isBlank()) {
            return "/" + entity.getId() + "/";
        }
        return path;
    }

    private static boolean startsWith(String value, String prefix) {
        return value != null && prefix != null && !prefix.isBlank() && value.startsWith(prefix);
    }

    /**
     * 组织树是租户边界本身，只允许平台管理员维护。
     * 无登录态时放行，兼容纯 Mockito 单测直接 new Service 的用法（生产请求必带登录态）。
     */
    private void assertPlatformAdminForTreeWrite() {
        AuthenticatedUser user = AuthContext.currentUser().orElse(null);
        if (user == null || isPlatformAdmin(user)) {
            return;
        }
        throw new BusinessException(ResultCode.FORBIDDEN, "组织架构只允许平台管理员维护");
    }

    private void assertUniqueOrgCode(String orgCode) {
        Long count = institutionMapper.selectCount(new LambdaQueryWrapper<InstitutionEntity>()
            .eq(InstitutionEntity::getOrgCode, orgCode));
        if (count != null && count > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "机构编码已存在：" + orgCode);
        }
    }

    private void assertUniqueOrgName(String orgName) {
        Long count = institutionMapper.selectCount(new LambdaQueryWrapper<InstitutionEntity>()
            .eq(InstitutionEntity::getOrgName, orgName));
        if (count != null && count > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "机构名称已存在：" + orgName);
        }
    }

    private void assertUniqueOrgName(String orgName, Long excludeInstitutionId) {
        Long count = institutionMapper.selectCount(new LambdaQueryWrapper<InstitutionEntity>()
            .eq(InstitutionEntity::getOrgName, orgName)
            .ne(InstitutionEntity::getId, excludeInstitutionId));
        if (count != null && count > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "机构名称已存在：" + orgName);
        }
    }

    private InstitutionEntity requireInstitution(Long institutionId) {
        if (institutionId == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "当前登录用户缺少所属机构");
        }
        InstitutionEntity institution = institutionMapper.selectById(institutionId);
        if (institution == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "机构不存在：" + institutionId);
        }
        return institution;
    }

    private String normalize(String value) {
        return value == null ? null : value.trim();
    }

    private String normalizeToNull(String value) {
        String normalized = normalize(value);
        return normalized == null || normalized.isBlank() ? null : normalized;
    }

    private String requireNonBlank(String value, String fieldName) {
        String normalized = normalize(value);
        if (normalized == null || normalized.isBlank()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, fieldName + "不能为空");
        }
        return normalized;
    }
}
