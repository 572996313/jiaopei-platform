package com.cornerstone.core.system;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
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
import com.cornerstone.core.system.dto.UpgradeRuleSaveRequest;
import com.cornerstone.core.system.dto.UpgradeRuleView;
import com.cornerstone.core.system.dto.UpgradeSeedTableSaveRequest;
import com.cornerstone.core.system.mapper.UpgradeInspectionMapper;
import com.cornerstone.core.system.mapper.UpgradeMigrationArchiveMapper;
import com.cornerstone.core.system.mapper.UpgradeOrderItemMapper;
import com.cornerstone.core.system.mapper.UpgradeOrderMapper;
import com.cornerstone.core.system.mapper.UpgradeProjectMapper;
import com.cornerstone.core.system.mapper.UpgradeRuleMapper;
import com.cornerstone.core.system.mapper.UpgradeSeedTableMapper;
import com.cornerstone.core.system.service.impl.UpgradeSupervisionServiceImpl;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 升级治理三期：监督看板、巡检、检查规则与种子表清单的单元测试。
 *
 * <p>锁定的行为边界：看板实时对账口径（违规/破坏性迁移、启用项目滞后计数、未闭环工单
 * 滞留天数与超期阈值、停用规则提示）、发现项 WARN 在前 INFO 在后、巡检落快照并序列化
 * 发现项、巡检历史 limit 夹在 1~100、规则键不可改且清空说明写空串、种子表名统一小写且
 * 重复拒绝、种子表删除走物理删除。事务与真实 SQL 语义由集成环境验证。</p>
 */
@ExtendWith(MockitoExtension.class)
class UpgradeSupervisionServiceImplTest {

    /** 单独跑本测试时没有 Spring 上下文，lambda 列名缓存要手动初始化（orderByDesc/eq 会立即取列名） */
    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, UpgradeMigrationArchiveEntity.class);
        TableInfoHelper.initTableInfo(assistant, UpgradeProjectEntity.class);
        TableInfoHelper.initTableInfo(assistant, UpgradeOrderEntity.class);
        TableInfoHelper.initTableInfo(assistant, UpgradeOrderItemEntity.class);
        TableInfoHelper.initTableInfo(assistant, UpgradeRuleEntity.class);
        TableInfoHelper.initTableInfo(assistant, UpgradeSeedTableEntity.class);
        TableInfoHelper.initTableInfo(assistant, UpgradeInspectionEntity.class);
    }

    @Mock
    private UpgradeMigrationArchiveMapper archiveMapper;
    @Mock
    private UpgradeProjectMapper projectMapper;
    @Mock
    private UpgradeOrderMapper orderMapper;
    @Mock
    private UpgradeOrderItemMapper itemMapper;
    @Mock
    private UpgradeRuleMapper ruleMapper;
    @Mock
    private UpgradeSeedTableMapper seedTableMapper;
    @Mock
    private UpgradeInspectionMapper inspectionMapper;

    private UpgradeSupervisionServiceImpl service() {
        return new UpgradeSupervisionServiceImpl(archiveMapper, projectMapper, orderMapper, itemMapper,
            ruleMapper, seedTableMapper, inspectionMapper);
    }

    private UpgradeMigrationArchiveEntity archive(Long id, String track, int version) {
        UpgradeMigrationArchiveEntity entity = new UpgradeMigrationArchiveEntity();
        entity.setId(id);
        entity.setTrack(track);
        entity.setVersion(version);
        entity.setFileName("V" + version + "__demo.sql");
        entity.setTitle("演示迁移");
        entity.setCategory("DDL");
        entity.setViolations(0);
        entity.setDestructive(false);
        return entity;
    }

    private UpgradeProjectEntity project(Long id, String code, String status, int appVersion, int coreVersion) {
        UpgradeProjectEntity entity = new UpgradeProjectEntity();
        entity.setId(id);
        entity.setProjectCode(code);
        entity.setProjectName("项目" + code);
        entity.setStatus(status);
        entity.setAppVersion(appVersion);
        entity.setCoreVersion(coreVersion);
        return entity;
    }

    private UpgradeOrderEntity order(Long id, Long projectId, String status, LocalDateTime createdAt) {
        UpgradeOrderEntity entity = new UpgradeOrderEntity();
        entity.setId(id);
        entity.setProjectId(projectId);
        entity.setProjectName("项目" + projectId);
        entity.setFromAppVersion(241);
        entity.setFromCoreVersion(206);
        entity.setTargetAppVersion(243);
        entity.setTargetCoreVersion(208);
        entity.setStatus(status);
        entity.setCreatedAt(createdAt);
        return entity;
    }

    private UpgradeOrderItemEntity item(Long id, Long orderId, String checkResult) {
        UpgradeOrderItemEntity entity = new UpgradeOrderItemEntity();
        entity.setId(id);
        entity.setOrderId(orderId);
        entity.setTrack("app");
        entity.setVersion(242);
        entity.setCheckResult(checkResult);
        return entity;
    }

    private UpgradeRuleEntity rule(Long id, String key, String name, boolean enabled, int sortNo) {
        UpgradeRuleEntity entity = new UpgradeRuleEntity();
        entity.setId(id);
        entity.setRuleKey(key);
        entity.setRuleName(name);
        entity.setDescription("说明");
        entity.setSeverity("BLOCK");
        entity.setEnabled(enabled);
        entity.setSortNo(sortNo);
        return entity;
    }

    private UpgradeInspectionEntity inspection(Long id, String findingsJson) {
        UpgradeInspectionEntity entity = new UpgradeInspectionEntity();
        entity.setId(id);
        entity.setRunAt(LocalDateTime.of(2026, 12, 30, 8, 0));
        entity.setTriggerType("SCHEDULED");
        entity.setFindingCount(1);
        entity.setWarnCount(1);
        entity.setSummary("发现 1 项，待关注 1 项");
        entity.setFindingsJson(findingsJson);
        return entity;
    }

    // ---------------------------------------------------------------- 看板

    @Test
    void dashboardComputesLagOpenOrdersAndFindings() {
        UpgradeMigrationArchiveEntity violation = archive(1L, "app", 243);
        violation.setViolations(2);
        violation.setViolationDetail("UPDATE 种子表 → sys_menu：UPDATE sys_menu SET ...");
        UpgradeMigrationArchiveEntity destructive = archive(2L, "core", 208);
        destructive.setDestructive(true);
        when(archiveMapper.selectList(any())).thenReturn(List.of(
            archive(3L, "app", 241), violation, archive(4L, "core", 207), destructive));
        when(projectMapper.selectList(any())).thenReturn(List.of(
            project(11L, "px-a", "active", 241, 206),
            project(12L, "px-b", "active", 243, 208),
            project(13L, "px-off", "disabled", 0, 0)));
        LocalDateTime twentyDaysAgo = LocalDateTime.now().minusDays(20);
        LocalDateTime yesterday = LocalDateTime.now().minusDays(1);
        when(orderMapper.selectList(any())).thenReturn(List.of(
            order(900L, 11L, "CHECKLIST_PENDING", twentyDaysAgo),
            order(901L, 12L, "ACCEPTED", twentyDaysAgo),
            order(902L, 12L, "EXECUTED", yesterday)));
        when(itemMapper.selectList(any())).thenReturn(List.of(
            item(1L, 900L, "RISKY"), item(2L, 900L, "PENDING"), item(3L, 902L, "CONFIRMED")));
        when(ruleMapper.selectList(any())).thenReturn(List.of(
            rule(1L, "seed.insert.guard-required", "种子表 INSERT 必须带守卫", true, 10),
            rule(2L, "ddl.destructive-warning", "破坏性 DDL 提醒", false, 40)));
        when(seedTableMapper.selectCount(any())).thenReturn(25L);
        when(inspectionMapper.selectList(any())).thenReturn(List.of());

        UpgradeDashboardView dashboard = service().dashboard();

        assertEquals(4, dashboard.archiveTotal());
        assertEquals(1, dashboard.archiveViolationCount());
        assertEquals(1, dashboard.archiveDestructiveCount());
        assertEquals(243, dashboard.latestAppVersion());
        assertEquals(208, dashboard.latestCoreVersion());
        assertEquals(3, dashboard.projectTotal());
        assertEquals(2, dashboard.activeProjectCount());
        assertEquals(1, dashboard.laggingProjectCount());
        assertEquals(2, dashboard.openOrderCount());
        assertEquals(1, dashboard.overdueOrderCount());
        assertEquals(2, dashboard.ruleTotal());
        assertEquals(1, dashboard.ruleDisabledCount());
        assertEquals(25, dashboard.seedTableCount());
        assertNull(dashboard.latestInspection());

        assertEquals(1, dashboard.laggingProjects().size());
        assertEquals(11L, dashboard.laggingProjects().get(0).projectId());
        assertEquals(1, dashboard.laggingProjects().get(0).appLagCount());
        assertEquals(2, dashboard.laggingProjects().get(0).coreLagCount());

        assertEquals(2, dashboard.openOrders().size());
        var overdueOrder = dashboard.openOrders().get(0);
        assertEquals(900L, overdueOrder.orderId());
        assertEquals(2, overdueOrder.itemTotal());
        assertEquals(1, overdueOrder.itemPending());
        assertEquals(1, overdueOrder.itemRisky());
        assertEquals(20, overdueOrder.ageDays());
        assertTrue(overdueOrder.overdue());
        assertFalse(dashboard.openOrders().get(1).overdue());

        assertEquals(1, dashboard.violationMigrations().size());
        assertEquals(2, dashboard.violationMigrations().get(0).violations());

        // 发现项：违规迁移、破坏性、项目滞后、有风险清单、工单超期（WARN）+ 停用规则（INFO）
        List<UpgradeFindingView> findings = dashboard.findings();
        assertEquals(6, findings.size());
        assertEquals(List.of("ARCHIVE_VIOLATION", "PROJECT_LAG", "ORDER_ITEM_RISKY", "ORDER_OVERDUE",
                "ARCHIVE_DESTRUCTIVE", "RULE_DISABLED"),
            findings.stream().map(UpgradeFindingView::code).toList());
        assertTrue(findings.subList(0, 4).stream().allMatch(f -> "WARN".equals(f.level())));
        assertTrue(findings.subList(4, 6).stream().allMatch(f -> "INFO".equals(f.level())));
        assertEquals(11L, findings.get(1).projectId());
        assertEquals(900L, findings.get(2).orderId());
        assertEquals(900L, findings.get(3).orderId());
    }

    @Test
    void dashboardHandlesEmptyTablesAndParsesLatestInspection() {
        when(archiveMapper.selectList(any())).thenReturn(List.of());
        when(projectMapper.selectList(any())).thenReturn(List.of());
        when(orderMapper.selectList(any())).thenReturn(List.of());
        when(ruleMapper.selectList(any())).thenReturn(List.of());
        when(seedTableMapper.selectCount(any())).thenReturn(0L);
        when(inspectionMapper.selectList(any())).thenReturn(List.of(inspection(1L,
            "[{\"code\":\"PROJECT_LAG\",\"level\":\"WARN\",\"title\":\"项目版本滞后\","
                + "\"detail\":\"说明\",\"projectId\":11,\"orderId\":null}]")));

        UpgradeDashboardView dashboard = service().dashboard();

        assertEquals(0, dashboard.archiveTotal());
        assertEquals(0, dashboard.latestAppVersion());
        assertEquals(0, dashboard.latestCoreVersion());
        assertEquals(0, dashboard.projectTotal());
        assertEquals(2, dashboard.findings().size());
        assertEquals("ARCHIVE_EMPTY", dashboard.findings().get(0).code());
        assertEquals("NO_PROJECT", dashboard.findings().get(1).code());
        assertNotNull(dashboard.latestInspection());
        assertEquals(1, dashboard.latestInspection().findings().size());
        assertEquals("PROJECT_LAG", dashboard.latestInspection().findings().get(0).code());
        assertEquals(11L, dashboard.latestInspection().findings().get(0).projectId());
    }

    // ---------------------------------------------------------------- 巡检

    @Test
    void runInspectionPersistsSnapshotAndNormalizesTrigger() {
        when(archiveMapper.selectList(any())).thenReturn(List.of(archive(1L, "app", 243)));
        when(projectMapper.selectList(any())).thenReturn(List.of(
            project(11L, "px-a", "active", 241, 206)));
        when(orderMapper.selectList(any())).thenReturn(List.of());
        when(ruleMapper.selectList(any())).thenReturn(List.of());
        when(seedTableMapper.selectCount(any())).thenReturn(25L);
        AtomicReference<UpgradeInspectionEntity> inserted = new AtomicReference<>();
        when(inspectionMapper.insert(any(UpgradeInspectionEntity.class))).thenAnswer(invocation -> {
            UpgradeInspectionEntity entity = invocation.getArgument(0);
            entity.setId(700L);
            inserted.set(entity);
            return 1;
        });

        UpgradeInspectionView view = service().runInspection(null);

        assertEquals(700L, view.id());
        assertEquals("MANUAL", view.triggerType());
        assertEquals(1, view.findingCount());
        assertEquals(1, view.warnCount());
        assertEquals("PROJECT_LAG", view.findings().get(0).code());
        assertTrue(view.summary().contains("发现 1 项"), view.summary());
        assertNotNull(inserted.get());
        assertEquals("MANUAL", inserted.get().getTriggerType());
        assertNotNull(inserted.get().getRunAt());
        assertTrue(inserted.get().getFindingsJson().contains("PROJECT_LAG"), inserted.get().getFindingsJson());
    }

    @Test
    void runInspectionKeepsScheduledTrigger() {
        when(archiveMapper.selectList(any())).thenReturn(List.of(archive(1L, "app", 243)));
        when(projectMapper.selectList(any())).thenReturn(List.of());
        when(orderMapper.selectList(any())).thenReturn(List.of());
        when(ruleMapper.selectList(any())).thenReturn(List.of());
        when(seedTableMapper.selectCount(any())).thenReturn(0L);
        when(inspectionMapper.insert(any(UpgradeInspectionEntity.class))).thenReturn(1);

        UpgradeInspectionView view = service().runInspection("SCHEDULED");

        assertEquals("SCHEDULED", view.triggerType());
        verify(inspectionMapper).insert(any(UpgradeInspectionEntity.class));
    }

    @Test
    void listInspectionsClampsLimitAndParsesFindings() {
        when(inspectionMapper.selectList(any())).thenReturn(List.of(inspection(1L,
            "[{\"code\":\"RULE_DISABLED\",\"level\":\"INFO\",\"title\":\"检查规则已停用\","
                + "\"detail\":\"说明\",\"projectId\":null,\"orderId\":null}]")));

        List<UpgradeInspectionView> rows = service().listInspections(500);

        assertEquals(1, rows.size());
        assertEquals("RULE_DISABLED", rows.get(0).findings().get(0).code());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<LambdaQueryWrapper<UpgradeInspectionEntity>> captor =
            ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(inspectionMapper).selectList(captor.capture());
        assertTrue(captor.getValue().getSqlSegment().contains("LIMIT 100"),
            captor.getValue().getSqlSegment());
    }

    @Test
    void listInspectionsToleratesBrokenFindingsJson() {
        when(inspectionMapper.selectList(any())).thenReturn(List.of(inspection(1L, "not-json")));

        List<UpgradeInspectionView> rows = service().listInspections(1);

        assertEquals(1, rows.size());
        assertTrue(rows.get(0).findings().isEmpty());
    }

    // ---------------------------------------------------------------- 规则维护

    @Test
    void listRulesMapsFieldsWithDefaults() {
        UpgradeRuleEntity rule = rule(1L, "seed.insert.guard-required", "种子表 INSERT 必须带守卫", true, 10);
        rule.setEnabled(null);
        rule.setSortNo(null);
        when(ruleMapper.selectList(any())).thenReturn(List.of(rule));

        List<UpgradeRuleView> rules = service().listRules();

        assertEquals(1, rules.size());
        assertFalse(rules.get(0).enabled());
        assertEquals(0, rules.get(0).sortNo());
        assertEquals("seed.insert.guard-required", rules.get(0).ruleKey());
    }

    @Test
    void updateRuleSavesEditableFieldsAndKeepsRuleKey() {
        when(ruleMapper.selectById(1L)).thenReturn(
            rule(1L, "seed.insert.guard-required", "旧名称", true, 10));

        UpgradeRuleView view = service().updateRule(1L,
            new UpgradeRuleSaveRequest("新名称", "新说明", "WARN", false, 5, "备注"));

        assertEquals("seed.insert.guard-required", view.ruleKey());
        assertEquals("新名称", view.ruleName());
        assertEquals("新说明", view.description());
        assertEquals("WARN", view.severity());
        assertFalse(view.enabled());
        assertEquals(5, view.sortNo());
        assertEquals("备注", view.remark());
        verify(ruleMapper).updateById(any(UpgradeRuleEntity.class));
    }

    @Test
    void updateRuleClearsDescriptionAndRemarkWithEmptyString() {
        when(ruleMapper.selectById(1L)).thenReturn(
            rule(1L, "seed.insert.guard-required", "旧名称", true, 10));

        UpgradeRuleView view = service().updateRule(1L,
            new UpgradeRuleSaveRequest("名称", null, null, null, null, null));

        assertEquals("", view.description());
        assertEquals("", view.remark());
        assertEquals("BLOCK", view.severity());
        assertTrue(view.enabled());
        assertEquals(10, view.sortNo());
    }

    @Test
    void updateRuleRejectsMissingRule() {
        when(ruleMapper.selectById(99L)).thenReturn(null);

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service().updateRule(99L,
                new UpgradeRuleSaveRequest("名称", null, null, null, null, null)));

        assertEquals(ResultCode.NOT_FOUND, exception.getResultCode());
        verify(ruleMapper, never()).updateById(any(UpgradeRuleEntity.class));
    }

    // ---------------------------------------------------------------- 种子表清单

    @Test
    void listSeedTablesMapsRows() {
        UpgradeSeedTableEntity row = new UpgradeSeedTableEntity();
        row.setId(1L);
        row.setTableName("sys_menu");
        row.setDescription("菜单");
        row.setCreatedAt(LocalDateTime.of(2026, 12, 30, 10, 0));
        when(seedTableMapper.selectList(any())).thenReturn(List.of(row));

        var rows = service().listSeedTables();

        assertEquals(1, rows.size());
        assertEquals("sys_menu", rows.get(0).tableName());
        assertEquals("菜单", rows.get(0).description());
        assertNotNull(rows.get(0).createdAt());
    }

    @Test
    void addSeedTableLowercasesNameAndInserts() {
        when(seedTableMapper.selectCount(any())).thenReturn(0L);
        when(seedTableMapper.insert(any(UpgradeSeedTableEntity.class))).thenAnswer(invocation -> {
            UpgradeSeedTableEntity entity = invocation.getArgument(0);
            entity.setId(50L);
            return 1;
        });

        var view = service().addSeedTable(new UpgradeSeedTableSaveRequest("Sys_NewSeed", " 新种子表 "));

        assertEquals("sys_newseed", view.tableName());
        assertEquals("新种子表", view.description());
        verify(seedTableMapper).insert(any(UpgradeSeedTableEntity.class));
    }

    @Test
    void addSeedTableRejectsDuplicateName() {
        when(seedTableMapper.selectCount(any())).thenReturn(1L);

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service().addSeedTable(new UpgradeSeedTableSaveRequest("sys_menu", null)));

        assertEquals(ResultCode.BAD_REQUEST, exception.getResultCode());
        assertTrue(exception.getMessage().contains("已存在"), exception.getMessage());
        verify(seedTableMapper, never()).insert(any(UpgradeSeedTableEntity.class));
    }

    @Test
    void deleteSeedTableUsesPhysicalDelete() {
        UpgradeSeedTableEntity row = new UpgradeSeedTableEntity();
        row.setId(50L);
        row.setTableName("sys_menu");
        when(seedTableMapper.selectById(50L)).thenReturn(row);

        service().deleteSeedTable(50L);

        verify(seedTableMapper).physicalDeleteById(50L);
    }

    @Test
    void deleteSeedTableRejectsMissingRow() {
        when(seedTableMapper.selectById(99L)).thenReturn(null);

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service().deleteSeedTable(99L));

        assertEquals(ResultCode.NOT_FOUND, exception.getResultCode());
        verify(seedTableMapper, never()).physicalDeleteById(any());
    }
}
