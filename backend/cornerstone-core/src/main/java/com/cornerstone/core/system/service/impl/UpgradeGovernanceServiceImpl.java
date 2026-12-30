package com.cornerstone.core.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.cornerstone.core.auth.context.AuthContext;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.status.CommonStatus;
import com.cornerstone.core.system.domain.entity.UpgradeMigrationArchiveEntity;
import com.cornerstone.core.system.domain.entity.UpgradeOrderEntity;
import com.cornerstone.core.system.domain.entity.UpgradeOrderItemEntity;
import com.cornerstone.core.system.domain.entity.UpgradeProjectDeviationEntity;
import com.cornerstone.core.system.domain.entity.UpgradeProjectEntity;
import com.cornerstone.core.system.dto.UpgradeDeviationSaveRequest;
import com.cornerstone.core.system.dto.UpgradeDeviationView;
import com.cornerstone.core.system.dto.UpgradeOrderCreateRequest;
import com.cornerstone.core.system.dto.UpgradeOrderDetailView;
import com.cornerstone.core.system.dto.UpgradeOrderItemCheckRequest;
import com.cornerstone.core.system.dto.UpgradeOrderItemView;
import com.cornerstone.core.system.dto.UpgradeOrderView;
import com.cornerstone.core.system.dto.UpgradeProjectSaveRequest;
import com.cornerstone.core.system.dto.UpgradeProjectView;
import com.cornerstone.core.system.mapper.UpgradeMigrationArchiveMapper;
import com.cornerstone.core.system.mapper.UpgradeOrderItemMapper;
import com.cornerstone.core.system.mapper.UpgradeOrderMapper;
import com.cornerstone.core.system.mapper.UpgradeProjectDeviationMapper;
import com.cornerstone.core.system.mapper.UpgradeProjectMapper;
import com.cornerstone.core.system.service.UpgradeGovernanceService;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * 升级治理二期服务实现：项目台账、偏差登记、升级工单状态机。
 *
 * <p>关键约束：</p>
 * <ul>
 *   <li>项目编码全局唯一（唯一索引兜底，DuplicateKeyException 转业务提示）；</li>
 *   <li>同一项目同时只允许一张进行中的升级工单（状态非 ACCEPTED/CANCELLED）；</li>
 *   <li>工单建单时把版本区间内迁移档案逐条快照为核对清单，档案后续重扫不影响在途工单；</li>
 *   <li>核对完成（CHECKLIST_PENDING → CHECKLIST_DONE）要求清单全部已签核且无 RISKY；
 *       其余状态顺位推进、不允许跳步，状态更新带「当前状态」条件防并发重复推进；</li>
 *   <li>验收通过（→ ACCEPTED）时要求项目当前版本仍等于建单快照，再把目标版本与验收时间回写项目台账。</li>
 * </ul>
 */
@Service
public class UpgradeGovernanceServiceImpl implements UpgradeGovernanceService {

    private static final String TRACK_APP = "app";
    private static final String TRACK_CORE = "core";

    private final UpgradeProjectMapper projectMapper;
    private final UpgradeProjectDeviationMapper deviationMapper;
    private final UpgradeOrderMapper orderMapper;
    private final UpgradeOrderItemMapper itemMapper;
    private final UpgradeMigrationArchiveMapper archiveMapper;

    public UpgradeGovernanceServiceImpl(UpgradeProjectMapper projectMapper,
                                        UpgradeProjectDeviationMapper deviationMapper,
                                        UpgradeOrderMapper orderMapper,
                                        UpgradeOrderItemMapper itemMapper,
                                        UpgradeMigrationArchiveMapper archiveMapper) {
        this.projectMapper = projectMapper;
        this.deviationMapper = deviationMapper;
        this.orderMapper = orderMapper;
        this.itemMapper = itemMapper;
        this.archiveMapper = archiveMapper;
    }

    // ---------------------------------------------------------------- 项目台账

    @Override
    public List<UpgradeProjectView> listProjects(String keyword, String status) {
        LambdaQueryWrapper<UpgradeProjectEntity> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like(UpgradeProjectEntity::getProjectCode, kw)
                .or().like(UpgradeProjectEntity::getProjectName, kw));
        }
        String normalizedStatus = CommonStatus.normalize(status);
        if (normalizedStatus != null) {
            wrapper.eq(UpgradeProjectEntity::getStatus, normalizedStatus);
        }
        wrapper.orderByDesc(UpgradeProjectEntity::getCreatedAt)
            .orderByDesc(UpgradeProjectEntity::getId);
        List<UpgradeProjectEntity> projects = projectMapper.selectList(wrapper);
        Map<Long, Long> deviationCounts = deviationMapper.selectList(
                new LambdaQueryWrapper<UpgradeProjectDeviationEntity>()
                    .select(UpgradeProjectDeviationEntity::getProjectId))
            .stream()
            .collect(Collectors.groupingBy(UpgradeProjectDeviationEntity::getProjectId, Collectors.counting()));
        return projects.stream()
            .map(project -> toProjectView(project, deviationCounts.getOrDefault(project.getId(), 0L)))
            .toList();
    }

    @Override
    @Transactional
    public UpgradeProjectView createProject(UpgradeProjectSaveRequest request) {
        String code = request.projectCode().trim();
        String name = request.projectName().trim();
        ensureProjectCodeUnique(code, null);
        UpgradeProjectEntity entity = new UpgradeProjectEntity();
        entity.setProjectCode(code);
        entity.setProjectName(name);
        entity.setAppVersion(request.appVersion() == null ? 0 : request.appVersion());
        entity.setCoreVersion(request.coreVersion() == null ? 0 : request.coreVersion());
        entity.setStatus(CommonStatus.requireValidOrDefault("状态", request.status()));
        entity.setRemark(request.remark());
        try {
            projectMapper.insert(entity);
        } catch (DuplicateKeyException ex) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "项目编码已存在：" + code);
        }
        return toProjectView(entity, 0L);
    }

    @Override
    @Transactional
    public UpgradeProjectView updateProject(Long id, UpgradeProjectSaveRequest request) {
        UpgradeProjectEntity entity = requireProject(id);
        String code = request.projectCode().trim();
        String name = request.projectName().trim();
        ensureProjectCodeUnique(code, id);
        entity.setProjectCode(code);
        entity.setProjectName(name);
        if (request.appVersion() != null) {
            entity.setAppVersion(request.appVersion());
        }
        if (request.coreVersion() != null) {
            entity.setCoreVersion(request.coreVersion());
        }
        String status = CommonStatus.requireValidIfPresent("状态", request.status());
        if (status != null) {
            entity.setStatus(status);
        }
        entity.setRemark(request.remark());
        try {
            projectMapper.updateById(entity);
        } catch (DuplicateKeyException ex) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "项目编码已存在：" + code);
        }
        Long deviationCount = deviationMapper.selectCount(
            new LambdaQueryWrapper<UpgradeProjectDeviationEntity>()
                .eq(UpgradeProjectDeviationEntity::getProjectId, id));
        return toProjectView(entity, deviationCount == null ? 0L : deviationCount);
    }

    @Override
    @Transactional
    public void deleteProject(Long id) {
        requireProject(id);
        Long activeOrders = orderMapper.selectCount(new LambdaQueryWrapper<UpgradeOrderEntity>()
            .eq(UpgradeOrderEntity::getProjectId, id)
            .notIn(UpgradeOrderEntity::getStatus,
                UpgradeOrderEntity.STATUS_ACCEPTED, UpgradeOrderEntity.STATUS_CANCELLED));
        if (activeOrders != null && activeOrders > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "项目存在 " + activeOrders + " 张进行中的升级工单，请先完成或取消后再删除");
        }
        deviationMapper.delete(new LambdaQueryWrapper<UpgradeProjectDeviationEntity>()
            .eq(UpgradeProjectDeviationEntity::getProjectId, id));
        projectMapper.deleteById(id);
    }

    // ---------------------------------------------------------------- 偏差登记

    @Override
    public List<UpgradeDeviationView> listDeviations(Long projectId) {
        requireProject(projectId);
        return deviationsOf(projectId);
    }

    @Override
    @Transactional
    public UpgradeDeviationView addDeviation(Long projectId, UpgradeDeviationSaveRequest request) {
        requireProject(projectId);
        UpgradeProjectDeviationEntity entity = new UpgradeProjectDeviationEntity();
        entity.setProjectId(projectId);
        entity.setDeviationType(request.deviationType());
        entity.setTargetName(request.targetName().trim());
        entity.setDescription(request.description());
        deviationMapper.insert(entity);
        return toDeviationView(entity);
    }

    @Override
    @Transactional
    public void deleteDeviation(Long projectId, Long deviationId) {
        requireProject(projectId);
        UpgradeProjectDeviationEntity deviation = deviationMapper.selectById(deviationId);
        if (deviation == null || !Objects.equals(deviation.getProjectId(), projectId)) {
            throw new BusinessException(ResultCode.NOT_FOUND, "偏差登记不存在");
        }
        deviationMapper.deleteById(deviationId);
    }

    // ---------------------------------------------------------------- 升级工单

    @Override
    public List<UpgradeOrderView> listOrders(Long projectId, String status) {
        LambdaQueryWrapper<UpgradeOrderEntity> wrapper = new LambdaQueryWrapper<>();
        if (projectId != null) {
            wrapper.eq(UpgradeOrderEntity::getProjectId, projectId);
        }
        String normalizedStatus = StringUtils.hasText(status) ? status.trim() : null;
        if (normalizedStatus != null) {
            wrapper.eq(UpgradeOrderEntity::getStatus, normalizedStatus);
        }
        wrapper.orderByDesc(UpgradeOrderEntity::getCreatedAt)
            .orderByDesc(UpgradeOrderEntity::getId);
        List<UpgradeOrderEntity> orders = orderMapper.selectList(wrapper);
        if (orders.isEmpty()) {
            return List.of();
        }
        List<Long> orderIds = orders.stream().map(UpgradeOrderEntity::getId).toList();
        Map<Long, List<UpgradeOrderItemEntity>> itemsByOrder = itemMapper.selectList(
                new LambdaQueryWrapper<UpgradeOrderItemEntity>()
                    .in(UpgradeOrderItemEntity::getOrderId, orderIds))
            .stream()
            .collect(Collectors.groupingBy(UpgradeOrderItemEntity::getOrderId));
        return orders.stream()
            .map(order -> toOrderView(order, itemsByOrder.getOrDefault(order.getId(), List.of())))
            .toList();
    }

    @Override
    public UpgradeOrderDetailView detailOrder(Long id) {
        UpgradeOrderEntity order = requireOrder(id);
        List<UpgradeOrderItemEntity> items = itemsOf(id);
        return new UpgradeOrderDetailView(toOrderView(order, items),
            items.stream().map(this::toItemView).toList(),
            deviationsOf(order.getProjectId()));
    }

    @Override
    @Transactional
    public UpgradeOrderDetailView createOrder(UpgradeOrderCreateRequest request) {
        UpgradeProjectEntity project = requireProject(request.projectId());
        int fromApp = project.getAppVersion() == null ? 0 : project.getAppVersion();
        int fromCore = project.getCoreVersion() == null ? 0 : project.getCoreVersion();
        int targetApp = request.targetAppVersion();
        int targetCore = request.targetCoreVersion();
        if (targetApp < fromApp) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "目标 app 轨版本（" + targetApp + "）不能低于项目当前版本（" + fromApp + "）");
        }
        if (targetCore < fromCore) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "目标 core 轨版本（" + targetCore + "）不能低于项目当前版本（" + fromCore + "）");
        }
        if (targetApp == fromApp && targetCore == fromCore) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "目标版本未高于项目当前版本，无需升级");
        }
        List<UpgradeOrderEntity> activeOrders = orderMapper.selectList(new LambdaQueryWrapper<UpgradeOrderEntity>()
            .eq(UpgradeOrderEntity::getProjectId, project.getId())
            .notIn(UpgradeOrderEntity::getStatus,
                UpgradeOrderEntity.STATUS_ACCEPTED, UpgradeOrderEntity.STATUS_CANCELLED));
        if (!activeOrders.isEmpty()) {
            UpgradeOrderEntity active = activeOrders.get(0);
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "项目已有进行中的升级工单（#" + active.getId() + " " + statusLabel(active.getStatus())
                    + "），请先完成或取消后再建新工单");
        }
        List<UpgradeMigrationArchiveEntity> archive = archiveMapper.selectList(
            new LambdaQueryWrapper<UpgradeMigrationArchiveEntity>()
                .and(w -> w
                    .nested(n -> n.eq(UpgradeMigrationArchiveEntity::getTrack, TRACK_APP)
                        .gt(UpgradeMigrationArchiveEntity::getVersion, fromApp)
                        .le(UpgradeMigrationArchiveEntity::getVersion, targetApp))
                    .or()
                    .nested(n -> n.eq(UpgradeMigrationArchiveEntity::getTrack, TRACK_CORE)
                        .gt(UpgradeMigrationArchiveEntity::getVersion, fromCore)
                        .le(UpgradeMigrationArchiveEntity::getVersion, targetCore)))
                .orderByAsc(UpgradeMigrationArchiveEntity::getTrack)
                .orderByAsc(UpgradeMigrationArchiveEntity::getVersion));
        if (archive.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "版本区间内没有可核对的迁移（请确认目标版本高于当前版本，且迁移档案已扫描完成）");
        }
        UpgradeOrderEntity order = new UpgradeOrderEntity();
        order.setProjectId(project.getId());
        order.setProjectName(project.getProjectName());
        order.setFromAppVersion(fromApp);
        order.setFromCoreVersion(fromCore);
        order.setTargetAppVersion(targetApp);
        order.setTargetCoreVersion(targetCore);
        order.setStatus(UpgradeOrderEntity.STATUS_CHECKLIST_PENDING);
        order.setRemark(request.remark());
        orderMapper.insert(order);
        for (UpgradeMigrationArchiveEntity row : archive) {
            UpgradeOrderItemEntity item = new UpgradeOrderItemEntity();
            item.setOrderId(order.getId());
            item.setTrack(row.getTrack());
            item.setVersion(row.getVersion());
            item.setTitle(row.getTitle());
            item.setCategory(row.getCategory());
            item.setSeedTables(row.getSeedTables());
            item.setViolations(row.getViolations() == null ? 0 : row.getViolations());
            item.setDestructive(Boolean.TRUE.equals(row.getDestructive()));
            item.setCheckResult(UpgradeOrderItemEntity.RESULT_PENDING);
            itemMapper.insert(item);
        }
        return detailOrder(order.getId());
    }

    @Override
    @Transactional
    public UpgradeOrderDetailView checkItem(Long orderId, Long itemId, UpgradeOrderItemCheckRequest request) {
        UpgradeOrderEntity order = requireOrder(orderId);
        if (!UpgradeOrderEntity.STATUS_CHECKLIST_PENDING.equals(order.getStatus())) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "只有待核对状态的工单可以签核清单（当前：" + statusLabel(order.getStatus()) + "）");
        }
        UpgradeOrderItemEntity item = itemMapper.selectById(itemId);
        if (item == null || !Objects.equals(item.getOrderId(), orderId)) {
            throw new BusinessException(ResultCode.NOT_FOUND, "核对清单明细不存在");
        }
        item.setCheckResult(request.checkResult());
        item.setCheckNote(request.checkNote());
        item.setCheckedBy(currentUserId());
        item.setCheckedAt(LocalDateTime.now());
        itemMapper.updateById(item);
        return detailOrder(orderId);
    }

    @Override
    @Transactional
    public UpgradeOrderDetailView advanceOrder(Long orderId) {
        UpgradeOrderEntity order = requireOrder(orderId);
        LocalDateTime now = LocalDateTime.now();
        String current = order.getStatus();
        switch (current) {
            case UpgradeOrderEntity.STATUS_CHECKLIST_PENDING -> {
                List<UpgradeOrderItemEntity> items = itemsOf(orderId);
                long pending = items.stream()
                    .filter(item -> UpgradeOrderItemEntity.RESULT_PENDING.equals(item.getCheckResult()))
                    .count();
                if (pending > 0) {
                    throw new BusinessException(ResultCode.BAD_REQUEST,
                        "还有 " + pending + " 条清单未核对，不能完成核对");
                }
                long risky = items.stream()
                    .filter(item -> UpgradeOrderItemEntity.RESULT_RISKY.equals(item.getCheckResult()))
                    .count();
                if (risky > 0) {
                    throw new BusinessException(ResultCode.BAD_REQUEST,
                        "还有 " + risky + " 条清单标记为有风险，请处理并重新签核后再推进");
                }
                transition(order, UpgradeOrderEntity.STATUS_CHECKLIST_DONE,
                    UpgradeOrderEntity::getChecklistDoneAt, now);
            }
            case UpgradeOrderEntity.STATUS_CHECKLIST_DONE ->
                transition(order, UpgradeOrderEntity.STATUS_REPLAY_VERIFIED,
                    UpgradeOrderEntity::getReplayVerifiedAt, now);
            case UpgradeOrderEntity.STATUS_REPLAY_VERIFIED ->
                transition(order, UpgradeOrderEntity.STATUS_EXECUTED,
                    UpgradeOrderEntity::getExecutedAt, now);
            case UpgradeOrderEntity.STATUS_EXECUTED -> {
                UpgradeProjectEntity project = projectMapper.selectById(order.getProjectId());
                if (project == null) {
                    throw new BusinessException(ResultCode.NOT_FOUND, "项目不存在，无法验收回写版本");
                }
                if (!Objects.equals(project.getAppVersion(), order.getFromAppVersion())
                    || !Objects.equals(project.getCoreVersion(), order.getFromCoreVersion())) {
                    throw new BusinessException(ResultCode.BAD_REQUEST,
                        "项目当前版本（app " + project.getAppVersion() + " / core " + project.getCoreVersion()
                            + "）与建单快照（app " + order.getFromAppVersion() + " / core "
                            + order.getFromCoreVersion() + "）不一致，请取消后按当前版本重新建单");
                }
                transition(order, UpgradeOrderEntity.STATUS_ACCEPTED,
                    UpgradeOrderEntity::getAcceptedAt, now);
                projectMapper.update(null, new LambdaUpdateWrapper<UpgradeProjectEntity>()
                    .eq(UpgradeProjectEntity::getId, project.getId())
                    .set(UpgradeProjectEntity::getAppVersion, order.getTargetAppVersion())
                    .set(UpgradeProjectEntity::getCoreVersion, order.getTargetCoreVersion())
                    .set(UpgradeProjectEntity::getLastUpgradeAt, now));
            }
            case UpgradeOrderEntity.STATUS_ACCEPTED, UpgradeOrderEntity.STATUS_CANCELLED ->
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "工单已结束（" + statusLabel(current) + "），不能继续推进");
            default -> throw new BusinessException(ResultCode.BAD_REQUEST, "未知的工单状态：" + current);
        }
        return detailOrder(orderId);
    }

    @Override
    @Transactional
    public UpgradeOrderDetailView cancelOrder(Long orderId) {
        UpgradeOrderEntity order = requireOrder(orderId);
        if (UpgradeOrderEntity.STATUS_ACCEPTED.equals(order.getStatus())
            || UpgradeOrderEntity.STATUS_CANCELLED.equals(order.getStatus())) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "工单已结束（" + statusLabel(order.getStatus()) + "），不能取消");
        }
        transition(order, UpgradeOrderEntity.STATUS_CANCELLED, UpgradeOrderEntity::getCancelledAt,
            LocalDateTime.now());
        return detailOrder(orderId);
    }

    // ---------------------------------------------------------------- 内部方法

    /**
     * 带「当前状态」条件的顺位推进：并发下两个请求同时推进同一张工单时只有一个成功，
     * 另一个更新 0 行被拒绝，避免跳步或时间戳错乱。
     */
    private void transition(UpgradeOrderEntity order,
                            String nextStatus,
                            SFunction<UpgradeOrderEntity, ?> timestampColumn,
                            LocalDateTime now) {
        int rows = orderMapper.update(null, new LambdaUpdateWrapper<UpgradeOrderEntity>()
            .eq(UpgradeOrderEntity::getId, order.getId())
            .eq(UpgradeOrderEntity::getStatus, order.getStatus())
            .set(UpgradeOrderEntity::getStatus, nextStatus)
            .set(timestampColumn, now));
        if (rows == 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "工单状态已变化，请刷新后重试");
        }
        order.setStatus(nextStatus);
    }

    private UpgradeProjectEntity requireProject(Long id) {
        UpgradeProjectEntity project = id == null ? null : projectMapper.selectById(id);
        if (project == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "项目不存在");
        }
        return project;
    }

    private UpgradeOrderEntity requireOrder(Long id) {
        UpgradeOrderEntity order = id == null ? null : orderMapper.selectById(id);
        if (order == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "升级工单不存在");
        }
        return order;
    }

    private void ensureProjectCodeUnique(String projectCode, Long excludeId) {
        LambdaQueryWrapper<UpgradeProjectEntity> wrapper = new LambdaQueryWrapper<UpgradeProjectEntity>()
            .eq(UpgradeProjectEntity::getProjectCode, projectCode);
        if (excludeId != null) {
            wrapper.ne(UpgradeProjectEntity::getId, excludeId);
        }
        Long count = projectMapper.selectCount(wrapper);
        if (count != null && count > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "项目编码已存在：" + projectCode);
        }
    }

    private List<UpgradeDeviationView> deviationsOf(Long projectId) {
        return deviationMapper.selectList(new LambdaQueryWrapper<UpgradeProjectDeviationEntity>()
                .eq(UpgradeProjectDeviationEntity::getProjectId, projectId)
                .orderByAsc(UpgradeProjectDeviationEntity::getCreatedAt)
                .orderByAsc(UpgradeProjectDeviationEntity::getId))
            .stream()
            .map(this::toDeviationView)
            .toList();
    }

    private List<UpgradeOrderItemEntity> itemsOf(Long orderId) {
        return itemMapper.selectList(new LambdaQueryWrapper<UpgradeOrderItemEntity>()
            .eq(UpgradeOrderItemEntity::getOrderId, orderId)
            .orderByAsc(UpgradeOrderItemEntity::getTrack)
            .orderByAsc(UpgradeOrderItemEntity::getVersion));
    }

    private Long currentUserId() {
        return AuthContext.requireUser().userId();
    }

    private UpgradeProjectView toProjectView(UpgradeProjectEntity entity, long deviationCount) {
        return new UpgradeProjectView(entity.getId(), entity.getProjectCode(), entity.getProjectName(),
            entity.getAppVersion(), entity.getCoreVersion(), entity.getLastUpgradeAt(),
            entity.getStatus(), entity.getRemark(), deviationCount, entity.getCreatedAt());
    }

    private UpgradeDeviationView toDeviationView(UpgradeProjectDeviationEntity entity) {
        return new UpgradeDeviationView(entity.getId(), entity.getProjectId(), entity.getDeviationType(),
            entity.getTargetName(), entity.getDescription(), entity.getCreatedAt());
    }

    private UpgradeOrderView toOrderView(UpgradeOrderEntity entity, List<UpgradeOrderItemEntity> items) {
        int pending = (int) items.stream()
            .filter(item -> UpgradeOrderItemEntity.RESULT_PENDING.equals(item.getCheckResult()))
            .count();
        int risky = (int) items.stream()
            .filter(item -> UpgradeOrderItemEntity.RESULT_RISKY.equals(item.getCheckResult()))
            .count();
        return new UpgradeOrderView(entity.getId(), entity.getProjectId(), entity.getProjectName(),
            entity.getFromAppVersion(), entity.getFromCoreVersion(),
            entity.getTargetAppVersion(), entity.getTargetCoreVersion(), entity.getStatus(),
            entity.getChecklistDoneAt(), entity.getReplayVerifiedAt(), entity.getExecutedAt(),
            entity.getAcceptedAt(), entity.getCancelledAt(), entity.getRemark(),
            items.size(), pending, risky, entity.getCreatedAt());
    }

    private UpgradeOrderItemView toItemView(UpgradeOrderItemEntity entity) {
        return new UpgradeOrderItemView(entity.getId(), entity.getOrderId(), entity.getTrack(),
            entity.getVersion(), entity.getTitle(), entity.getCategory(), entity.getSeedTables(),
            entity.getViolations(), entity.getDestructive(), entity.getCheckResult(),
            entity.getCheckNote(), entity.getCheckedBy(), entity.getCheckedAt());
    }

    private static String statusLabel(String status) {
        if (status == null) {
            return "未知";
        }
        return switch (status) {
            case UpgradeOrderEntity.STATUS_CHECKLIST_PENDING -> "待核对";
            case UpgradeOrderEntity.STATUS_CHECKLIST_DONE -> "核对完成";
            case UpgradeOrderEntity.STATUS_REPLAY_VERIFIED -> "回放已验证";
            case UpgradeOrderEntity.STATUS_EXECUTED -> "已执行";
            case UpgradeOrderEntity.STATUS_ACCEPTED -> "已验收";
            case UpgradeOrderEntity.STATUS_CANCELLED -> "已取消";
            default -> status;
        };
    }
}
