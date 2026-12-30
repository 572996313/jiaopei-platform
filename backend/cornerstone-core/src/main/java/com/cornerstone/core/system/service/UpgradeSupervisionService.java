package com.cornerstone.core.system.service;

import com.cornerstone.core.system.dto.UpgradeDashboardView;
import com.cornerstone.core.system.dto.UpgradeInspectionView;
import com.cornerstone.core.system.dto.UpgradeRuleSaveRequest;
import com.cornerstone.core.system.dto.UpgradeRuleView;
import com.cornerstone.core.system.dto.UpgradeSeedTableSaveRequest;
import com.cornerstone.core.system.dto.UpgradeSeedTableView;
import java.util.List;

/**
 * 升级治理三期服务：监督看板、巡检、检查规则与种子表清单维护。
 *
 * <p>核心口径不变：工具只摆事实，合并决策永远人工。看板与巡检都是只读对账
 * （档案违规/破坏性、项目版本滞后、未闭环工单滞留与有风险清单、规则停用），
 * 巡检只新增一条巡检记录快照，不改任何业务数据。</p>
 */
public interface UpgradeSupervisionService {

    /** 监督看板：迁移合规、项目滞后、未闭环工单、规则停用与最近一次巡检快照（全部实时计算）。 */
    UpgradeDashboardView dashboard();

    /** 立即巡检：实时对账并落一条巡检记录快照，返回该次巡检结果。 */
    UpgradeInspectionView runInspection(String triggerType);

    /** 巡检历史（按巡检时间倒序，limit 夹在 1~100）。 */
    List<UpgradeInspectionView> listInspections(int limit);

    /** 检查规则列表（按排序号）。 */
    List<UpgradeRuleView> listRules();

    /** 维护检查规则（只改名称/说明/严重度/启停/排序/备注，规则键不可改）。 */
    UpgradeRuleView updateRule(Long id, UpgradeRuleSaveRequest request);

    /** 种子表清单列表（按表名）。 */
    List<UpgradeSeedTableView> listSeedTables();

    /** 新增种子表（表名唯一，统一转小写）。 */
    UpgradeSeedTableView addSeedTable(UpgradeSeedTableSaveRequest request);

    /** 删除种子表（物理删除，删了可再建同名）。 */
    void deleteSeedTable(Long id);
}
