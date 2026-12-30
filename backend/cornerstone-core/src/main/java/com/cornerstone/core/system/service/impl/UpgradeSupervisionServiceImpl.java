package com.cornerstone.core.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.status.CommonStatus;
import com.cornerstone.core.system.domain.entity.UpgradeInspectionEntity;
import com.cornerstone.core.system.domain.entity.UpgradeMigrationArchiveEntity;
import com.cornerstone.core.system.domain.entity.UpgradeOrderEntity;
import com.cornerstone.core.system.domain.entity.UpgradeOrderItemEntity;
import com.cornerstone.core.system.domain.entity.UpgradeProjectEntity;
import com.cornerstone.core.system.domain.entity.UpgradeRuleEntity;
import com.cornerstone.core.system.domain.entity.UpgradeSeedTableEntity;
import com.cornerstone.core.system.dto.UpgradeDashboardView;
import com.cornerstone.core.system.dto.UpgradeFindingView;
import com.cornerstone.core.system.dto.UpgradeInspectionView;
import com.cornerstone.core.system.dto.UpgradeOpenOrderView;
import com.cornerstone.core.system.dto.UpgradeProjectLagView;
import com.cornerstone.core.system.dto.UpgradeRuleSaveRequest;
import com.cornerstone.core.system.dto.UpgradeRuleView;
import com.cornerstone.core.system.dto.UpgradeSeedTableSaveRequest;
import com.cornerstone.core.system.dto.UpgradeSeedTableView;
import com.cornerstone.core.system.dto.UpgradeViolationMigrationView;
import com.cornerstone.core.system.mapper.UpgradeInspectionMapper;
import com.cornerstone.core.system.mapper.UpgradeMigrationArchiveMapper;
import com.cornerstone.core.system.mapper.UpgradeOrderItemMapper;
import com.cornerstone.core.system.mapper.UpgradeOrderMapper;
import com.cornerstone.core.system.mapper.UpgradeProjectMapper;
import com.cornerstone.core.system.mapper.UpgradeRuleMapper;
import com.cornerstone.core.system.mapper.UpgradeSeedTableMapper;
import com.cornerstone.core.system.service.UpgradeSupervisionService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * 升级治理三期服务实现：监督看板、巡检、检查规则与种子表清单维护。
 *
 * <p>看板与巡检共用同一套实时对账（{@link #compute()}）：</p>
 * <ul>
 *   <li>迁移档案：违规迁移、破坏性迁移、两轨最新版本；</li>
 *   <li>项目台账：启用项目里当前版本落后于产品最新版本的记为滞后项目；</li>
 *   <li>升级工单：非 ACCEPTED/CANCELLED 的记为未闭环，建单滞留超过 14 天记为超期，
 *       核对清单里有 RISKY 的单独提示；</li>
 *   <li>检查规则：停用的规则提示（扫描器会跳过该检查）。</li>
 * </ul>
 * <p>巡检只落一条结果快照（{@code sys_upgrade_inspection}），发现项 JSON 序列化存储；
 * 历史记录按巡检时间倒序，limit 夹在 1~100。</p>
 */
@Slf4j
@Service
public class UpgradeSupervisionServiceImpl implements UpgradeSupervisionService {

    private static final String TRACK_APP = "app";
    private static final String TRACK_CORE = "core";
    private static final String LEVEL_WARN = "WARN";
    private static final String LEVEL_INFO = "INFO";
    private static final String FINDING_ARCHIVE_VIOLATION = "ARCHIVE_VIOLATION";
    private static final String FINDING_ARCHIVE_DESTRUCTIVE = "ARCHIVE_DESTRUCTIVE";
    private static final String FINDING_PROJECT_LAG = "PROJECT_LAG";
    private static final String FINDING_ORDER_ITEM_RISKY = "ORDER_ITEM_RISKY";
    private static final String FINDING_ORDER_OVERDUE = "ORDER_OVERDUE";
    private static final String FINDING_RULE_DISABLED = "RULE_DISABLED";
    private static final String FINDING_ARCHIVE_EMPTY = "ARCHIVE_EMPTY";
    private static final String FINDING_NO_PROJECT = "NO_PROJECT";

    /** 工单建单滞留超过该天数记为超期（看板与巡检同口径） */
    static final int OVERDUE_DAYS = 14;
    private static final int INSPECTION_LIMIT_MIN = 1;
    private static final int INSPECTION_LIMIT_MAX = 100;
    private static final int SUMMARY_MAX = 500;

    private static final ObjectMapper JSON = new ObjectMapper();

    private final UpgradeMigrationArchiveMapper archiveMapper;
    private final UpgradeProjectMapper projectMapper;
    private final UpgradeOrderMapper orderMapper;
    private final UpgradeOrderItemMapper itemMapper;
    private final UpgradeRuleMapper ruleMapper;
    private final UpgradeSeedTableMapper seedTableMapper;
    private final UpgradeInspectionMapper inspectionMapper;

    public UpgradeSupervisionServiceImpl(UpgradeMigrationArchiveMapper archiveMapper,
                                         UpgradeProjectMapper projectMapper,
                                         UpgradeOrderMapper orderMapper,
                                         UpgradeOrderItemMapper itemMapper,
                                         UpgradeRuleMapper ruleMapper,
                                         UpgradeSeedTableMapper seedTableMapper,
                                         UpgradeInspectionMapper inspectionMapper) {
        this.archiveMapper = archiveMapper;
        this.projectMapper = projectMapper;
        this.orderMapper = orderMapper;
        this.itemMapper = itemMapper;
        this.ruleMapper = ruleMapper;
        this.seedTableMapper = seedTableMapper;
        this.inspectionMapper = inspectionMapper;
    }

    // ---------------------------------------------------------------- 看板与巡检

    @Override
    public UpgradeDashboardView dashboard() {
        Computed computed = compute();
        UpgradeInspectionView latest = latestInspection();
        return new UpgradeDashboardView(
            computed.archiveTotal, computed.archiveViolationCount, computed.archiveDestructiveCount,
            computed.latestAppVersion, computed.latestCoreVersion,
            computed.projectTotal, computed.activeProjectCount, computed.laggingProjects.size(),
            computed.openOrders.size(), computed.overdueOrderCount,
            computed.ruleTotal, computed.ruleDisabledCount, computed.seedTableCount,
            latest, computed.findings, computed.laggingProjects, computed.openOrders,
            computed.violationMigrations);
    }

    @Override
    @Transactional
    public UpgradeInspectionView runInspection(String triggerType) {
        String normalized = UpgradeInspectionEntity.TRIGGER_SCHEDULED.equals(triggerType)
            ? UpgradeInspectionEntity.TRIGGER_SCHEDULED : UpgradeInspectionEntity.TRIGGER_MANUAL;
        Computed computed = compute();
        int warnCount = (int) computed.findings.stream()
            .filter(finding -> LEVEL_WARN.equals(finding.level()))
            .count();
        UpgradeInspectionEntity entity = new UpgradeInspectionEntity();
        entity.setRunAt(LocalDateTime.now());
        entity.setTriggerType(normalized);
        entity.setFindingCount(computed.findings.size());
        entity.setWarnCount(warnCount);
        entity.setSummary(summarize(computed, warnCount));
        entity.setFindingsJson(writeFindings(computed.findings));
        inspectionMapper.insert(entity);
        return new UpgradeInspectionView(entity.getId(), entity.getRunAt(), entity.getTriggerType(),
            entity.getFindingCount(), entity.getWarnCount(), entity.getSummary(), computed.findings);
    }

    @Override
    public List<UpgradeInspectionView> listInspections(int limit) {
        int size = Math.max(INSPECTION_LIMIT_MIN, Math.min(limit, INSPECTION_LIMIT_MAX));
        List<UpgradeInspectionEntity> rows = inspectionMapper.selectList(
            new LambdaQueryWrapper<UpgradeInspectionEntity>()
                .orderByDesc(UpgradeInspectionEntity::getRunAt)
                .orderByDesc(UpgradeInspectionEntity::getId)
                .last("LIMIT " + size));
        return rows.stream().map(this::toInspectionView).toList();
    }

    private UpgradeInspectionView latestInspection() {
        List<UpgradeInspectionEntity> rows = inspectionMapper.selectList(
            new LambdaQueryWrapper<UpgradeInspectionEntity>()
                .orderByDesc(UpgradeInspectionEntity::getRunAt)
                .orderByDesc(UpgradeInspectionEntity::getId)
                .last("LIMIT 1"));
        return rows.isEmpty() ? null : toInspectionView(rows.get(0));
    }

    /**
     * 实时对账（看板与巡检共用）：读四类数据算指标与发现项，不改任何数据。
     * 发现项按「待关注 WARN 在前、提示 INFO 在后」稳定排序。
     */
    private Computed compute() {
        List<UpgradeMigrationArchiveEntity> archives = archiveMapper.selectList(null);
        List<UpgradeRuleEntity> rules = ruleMapper.selectList(new LambdaQueryWrapper<UpgradeRuleEntity>()
            .orderByAsc(UpgradeRuleEntity::getSortNo)
            .orderByAsc(UpgradeRuleEntity::getId));
        Long seedTableCount = seedTableMapper.selectCount(null);
        List<UpgradeProjectEntity> projects = projectMapper.selectList(null);
        List<UpgradeOrderEntity> orders = orderMapper.selectList(null);

        int latestApp = archives.stream()
            .filter(row -> TRACK_APP.equals(row.getTrack()))
            .mapToInt(row -> row.getVersion() == null ? 0 : row.getVersion())
            .max().orElse(0);
        int latestCore = archives.stream()
            .filter(row -> TRACK_CORE.equals(row.getTrack()))
            .mapToInt(row -> row.getVersion() == null ? 0 : row.getVersion())
            .max().orElse(0);

        List<UpgradeMigrationArchiveEntity> violating = archives.stream()
            .filter(row -> row.getViolations() != null && row.getViolations() > 0)
            .sorted(Comparator.comparing(UpgradeMigrationArchiveEntity::getTrack)
                .thenComparing(row -> row.getVersion() == null ? 0 : row.getVersion()))
            .toList();
        List<UpgradeMigrationArchiveEntity> destructive = archives.stream()
            .filter(row -> Boolean.TRUE.equals(row.getDestructive()))
            .sorted(Comparator.comparing(UpgradeMigrationArchiveEntity::getTrack)
                .thenComparing(row -> row.getVersion() == null ? 0 : row.getVersion()))
            .toList();

        List<UpgradeFindingView> findings = new ArrayList<>();

        List<UpgradeViolationMigrationView> violationMigrations = violating.stream()
            .map(row -> new UpgradeViolationMigrationView(row.getId(), row.getTrack(), row.getVersion(),
                row.getFileName(), row.getTitle(), row.getCategory(), row.getViolations(),
                row.getViolationDetail(), Boolean.TRUE.equals(row.getDestructive())))
            .toList();
        for (UpgradeViolationMigrationView row : violationMigrations) {
            findings.add(new UpgradeFindingView(FINDING_ARCHIVE_VIOLATION, LEVEL_WARN,
                "迁移档案存在违规",
                row.track() + " V" + row.version() + " " + row.fileName() + "：" + row.violations()
                    + " 处违规（详情见下方违规迁移列表）",
                null, null));
        }
        for (UpgradeMigrationArchiveEntity row : destructive) {
            findings.add(new UpgradeFindingView(FINDING_ARCHIVE_DESTRUCTIVE, LEVEL_INFO,
                "迁移含破坏性 DDL",
                row.getTrack() + " V" + row.getVersion() + " " + row.getFileName()
                    + "：升级前需逐项目评估，必要时摘出分批执行",
                null, null));
        }

        List<UpgradeProjectEntity> activeProjects = projects.stream()
            .filter(project -> CommonStatus.ACTIVE.equals(project.getStatus()))
            .toList();
        List<UpgradeProjectLagView> laggingProjects = new ArrayList<>();
        for (UpgradeProjectEntity project : activeProjects) {
            int appVersion = project.getAppVersion() == null ? 0 : project.getAppVersion();
            int coreVersion = project.getCoreVersion() == null ? 0 : project.getCoreVersion();
            int appLag = (int) archives.stream()
                .filter(row -> TRACK_APP.equals(row.getTrack()) && row.getVersion() != null
                    && row.getVersion() > appVersion)
                .count();
            int coreLag = (int) archives.stream()
                .filter(row -> TRACK_CORE.equals(row.getTrack()) && row.getVersion() != null
                    && row.getVersion() > coreVersion)
                .count();
            if (appLag > 0 || coreLag > 0) {
                laggingProjects.add(new UpgradeProjectLagView(project.getId(), project.getProjectCode(),
                    project.getProjectName(), appVersion, coreVersion, appLag, coreLag,
                    project.getLastUpgradeAt()));
            }
        }
        laggingProjects.sort(Comparator.comparingInt(
            (UpgradeProjectLagView row) -> row.appLagCount() + row.coreLagCount()).reversed());
        for (UpgradeProjectLagView row : laggingProjects) {
            findings.add(new UpgradeFindingView(FINDING_PROJECT_LAG, LEVEL_WARN,
                "项目版本滞后",
                "项目「" + row.projectName() + "」当前 app V" + row.appVersion() + " / core V"
                    + row.coreVersion() + "，落后 app 轨 " + row.appLagCount() + " 个 / core 轨 "
                    + row.coreLagCount() + " 个迁移（产品最新 app V" + latestApp + " / core V"
                    + latestCore + "）",
                row.projectId(), null));
        }

        List<UpgradeOrderEntity> openOrderEntities = orders.stream()
            .filter(order -> !UpgradeOrderEntity.STATUS_ACCEPTED.equals(order.getStatus())
                && !UpgradeOrderEntity.STATUS_CANCELLED.equals(order.getStatus()))
            .sorted(Comparator.comparing(UpgradeOrderEntity::getCreatedAt,
                    Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(UpgradeOrderEntity::getId))
            .toList();
        Map<Long, List<UpgradeOrderItemEntity>> itemsByOrder = openOrderEntities.isEmpty()
            ? Map.of()
            : itemMapper.selectList(new LambdaQueryWrapper<UpgradeOrderItemEntity>()
                    .in(UpgradeOrderItemEntity::getOrderId,
                        openOrderEntities.stream().map(UpgradeOrderEntity::getId).toList()))
                .stream()
                .collect(Collectors.groupingBy(UpgradeOrderItemEntity::getOrderId));
        LocalDate today = LocalDate.now();
        List<UpgradeOpenOrderView> openOrders = new ArrayList<>();
        int overdueOrderCount = 0;
        for (UpgradeOrderEntity order : openOrderEntities) {
            List<UpgradeOrderItemEntity> items = itemsByOrder.getOrDefault(order.getId(), List.of());
            int pending = (int) items.stream()
                .filter(item -> UpgradeOrderItemEntity.RESULT_PENDING.equals(item.getCheckResult()))
                .count();
            int risky = (int) items.stream()
                .filter(item -> UpgradeOrderItemEntity.RESULT_RISKY.equals(item.getCheckResult()))
                .count();
            long ageDays = order.getCreatedAt() == null ? 0
                : Math.max(0, ChronoUnit.DAYS.between(order.getCreatedAt().toLocalDate(), today));
            boolean overdue = ageDays > OVERDUE_DAYS;
            if (overdue) {
                overdueOrderCount++;
            }
            openOrders.add(new UpgradeOpenOrderView(order.getId(), order.getProjectId(),
                order.getProjectName(), order.getStatus(), order.getTargetAppVersion(),
                order.getTargetCoreVersion(), items.size(), pending, risky, ageDays, overdue,
                order.getCreatedAt()));
            if (risky > 0) {
                findings.add(new UpgradeFindingView(FINDING_ORDER_ITEM_RISKY, LEVEL_WARN,
                    "升级工单存在有风险清单",
                    "工单 #" + order.getId() + "（" + order.getProjectName() + "）有 " + risky
                        + " 条核对清单标记为有风险，需处理后再推进",
                    order.getProjectId(), order.getId()));
            }
            if (overdue) {
                findings.add(new UpgradeFindingView(FINDING_ORDER_OVERDUE, LEVEL_WARN,
                    "升级工单滞留超期",
                    "工单 #" + order.getId() + "（" + order.getProjectName() + "，"
                        + orderStatusLabel(order.getStatus()) + "）已滞留 " + ageDays + " 天（超过 "
                        + OVERDUE_DAYS + " 天）",
                    order.getProjectId(), order.getId()));
            }
        }

        int ruleDisabledCount = 0;
        for (UpgradeRuleEntity rule : rules) {
            if (!Boolean.TRUE.equals(rule.getEnabled())) {
                ruleDisabledCount++;
                findings.add(new UpgradeFindingView(FINDING_RULE_DISABLED, LEVEL_INFO,
                    "检查规则已停用",
                    "规则「" + rule.getRuleName() + "」（" + rule.getRuleKey()
                        + "）已停用，迁移档案扫描时跳过该检查",
                    null, null));
            }
        }

        if (archives.isEmpty()) {
            findings.add(new UpgradeFindingView(FINDING_ARCHIVE_EMPTY, LEVEL_INFO,
                "迁移档案为空", "尚未扫描到迁移文件，请确认迁移档案扫描器已执行", null, null));
        }
        if (projects.isEmpty()) {
            findings.add(new UpgradeFindingView(FINDING_NO_PROJECT, LEVEL_INFO,
                "尚未登记项目台账", "还没有项目登记到项目台账，版本滞后对账无从谈起", null, null));
        }
        // 待关注在前、提示在后（List.sort 稳定，同级别保持生成顺序）
        findings.sort(Comparator.comparingInt(finding -> LEVEL_WARN.equals(finding.level()) ? 0 : 1));

        return new Computed(findings, laggingProjects, openOrders, violationMigrations,
            archives.size(), violating.size(), destructive.size(), latestApp, latestCore,
            projects.size(), activeProjects.size(), overdueOrderCount,
            rules.size(), ruleDisabledCount,
            seedTableCount == null ? 0 : seedTableCount.intValue());
    }

    private String summarize(Computed computed, int warnCount) {
        String summary = "发现 " + computed.findings.size() + " 项，待关注 " + warnCount + " 项"
            + "（违规迁移 " + computed.archiveViolationCount
            + "、破坏性迁移 " + computed.archiveDestructiveCount
            + "、滞后项目 " + computed.laggingProjects.size()
            + "、未闭环工单 " + computed.openOrders.size()
            + "（超期 " + computed.overdueOrderCount + "）"
            + "、停用规则 " + computed.ruleDisabledCount + "）";
        return summary.length() <= SUMMARY_MAX ? summary : summary.substring(0, SUMMARY_MAX);
    }

    private String writeFindings(List<UpgradeFindingView> findings) {
        try {
            return JSON.writeValueAsString(findings);
        } catch (Exception e) {
            log.warn("巡检发现项序列化失败：{}", e.getMessage());
            return "[]";
        }
    }

    private List<UpgradeFindingView> readFindings(String json) {
        if (!StringUtils.hasText(json)) {
            return List.of();
        }
        try {
            return JSON.readValue(json, new TypeReference<List<UpgradeFindingView>>() {
            });
        } catch (Exception e) {
            log.warn("巡检发现项反序列化失败：{}", e.getMessage());
            return List.of();
        }
    }

    private UpgradeInspectionView toInspectionView(UpgradeInspectionEntity entity) {
        return new UpgradeInspectionView(entity.getId(), entity.getRunAt(), entity.getTriggerType(),
            entity.getFindingCount() == null ? 0 : entity.getFindingCount(),
            entity.getWarnCount() == null ? 0 : entity.getWarnCount(),
            entity.getSummary(), readFindings(entity.getFindingsJson()));
    }

    // ---------------------------------------------------------------- 规则维护

    @Override
    public List<UpgradeRuleView> listRules() {
        return ruleMapper.selectList(new LambdaQueryWrapper<UpgradeRuleEntity>()
                .orderByAsc(UpgradeRuleEntity::getSortNo)
                .orderByAsc(UpgradeRuleEntity::getId))
            .stream()
            .map(this::toRuleView)
            .toList();
    }

    @Override
    @Transactional
    public UpgradeRuleView updateRule(Long id, UpgradeRuleSaveRequest request) {
        UpgradeRuleEntity entity = id == null ? null : ruleMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "检查规则不存在");
        }
        entity.setRuleName(request.ruleName().trim());
        // 说明/备注用空串而不是 null：updateById 忽略 null，清空时要显式写空串才落库
        entity.setDescription(request.description() == null ? "" : request.description().trim());
        if (request.severity() != null) {
            entity.setSeverity(request.severity());
        }
        if (request.enabled() != null) {
            entity.setEnabled(request.enabled());
        }
        if (request.sortNo() != null) {
            entity.setSortNo(request.sortNo());
        }
        entity.setRemark(request.remark() == null ? "" : request.remark().trim());
        ruleMapper.updateById(entity);
        return toRuleView(entity);
    }

    // ---------------------------------------------------------------- 种子表清单

    @Override
    public List<UpgradeSeedTableView> listSeedTables() {
        return seedTableMapper.selectList(new LambdaQueryWrapper<UpgradeSeedTableEntity>()
                .orderByAsc(UpgradeSeedTableEntity::getTableName))
            .stream()
            .map(this::toSeedTableView)
            .toList();
    }

    @Override
    @Transactional
    public UpgradeSeedTableView addSeedTable(UpgradeSeedTableSaveRequest request) {
        String tableName = request.tableName().trim().toLowerCase(Locale.ROOT);
        Long count = seedTableMapper.selectCount(new LambdaQueryWrapper<UpgradeSeedTableEntity>()
            .eq(UpgradeSeedTableEntity::getTableName, tableName));
        if (count != null && count > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "种子表已存在：" + tableName);
        }
        UpgradeSeedTableEntity entity = new UpgradeSeedTableEntity();
        entity.setTableName(tableName);
        entity.setDescription(request.description() == null ? "" : request.description().trim());
        try {
            seedTableMapper.insert(entity);
        } catch (DuplicateKeyException ex) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "种子表已存在：" + tableName);
        }
        return toSeedTableView(entity);
    }

    @Override
    @Transactional
    public void deleteSeedTable(Long id) {
        UpgradeSeedTableEntity entity = id == null ? null : seedTableMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "种子表不存在");
        }
        // 物理删除：删了再建同名属正常工作流，逻辑删除墓碑会撞唯一键
        seedTableMapper.physicalDeleteById(id);
    }

    // ---------------------------------------------------------------- 内部方法

    private UpgradeRuleView toRuleView(UpgradeRuleEntity entity) {
        return new UpgradeRuleView(entity.getId(), entity.getRuleKey(), entity.getRuleName(),
            entity.getDescription(), entity.getSeverity(), Boolean.TRUE.equals(entity.getEnabled()),
            entity.getSortNo() == null ? 0 : entity.getSortNo(), entity.getRemark(),
            entity.getUpdatedAt());
    }

    private UpgradeSeedTableView toSeedTableView(UpgradeSeedTableEntity entity) {
        return new UpgradeSeedTableView(entity.getId(), entity.getTableName(),
            entity.getDescription(), entity.getCreatedAt());
    }

    private static String orderStatusLabel(String status) {
        if (status == null) {
            return "未知";
        }
        return switch (status) {
            case UpgradeOrderEntity.STATUS_CHECKLIST_PENDING -> "待核对";
            case UpgradeOrderEntity.STATUS_CHECKLIST_DONE -> "核对完成";
            case UpgradeOrderEntity.STATUS_REPLAY_VERIFIED -> "回放已验证";
            case UpgradeOrderEntity.STATUS_EXECUTED -> "已执行";
            default -> status;
        };
    }

    /** 一次实时对账的计算结果（看板与巡检共用）。 */
    private record Computed(
        List<UpgradeFindingView> findings,
        List<UpgradeProjectLagView> laggingProjects,
        List<UpgradeOpenOrderView> openOrders,
        List<UpgradeViolationMigrationView> violationMigrations,
        int archiveTotal,
        int archiveViolationCount,
        int archiveDestructiveCount,
        int latestAppVersion,
        int latestCoreVersion,
        int projectTotal,
        int activeProjectCount,
        int overdueOrderCount,
        int ruleTotal,
        int ruleDisabledCount,
        int seedTableCount
    ) {
    }
}
