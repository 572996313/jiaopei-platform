package com.cornerstone.core.system.service;

import com.cornerstone.core.system.dto.UpgradeDeviationSaveRequest;
import com.cornerstone.core.system.dto.UpgradeDeviationView;
import com.cornerstone.core.system.dto.UpgradeOrderCreateRequest;
import com.cornerstone.core.system.dto.UpgradeOrderDetailView;
import com.cornerstone.core.system.dto.UpgradeOrderItemCheckRequest;
import com.cornerstone.core.system.dto.UpgradeOrderView;
import com.cornerstone.core.system.dto.UpgradeProjectSaveRequest;
import com.cornerstone.core.system.dto.UpgradeProjectView;
import java.util.List;

/**
 * 升级治理二期服务：项目台账、项目偏差登记、升级工单状态机。
 *
 * <p>核心口径（见 docs/升级治理蓝图）：工具只摆事实，合并决策永远人工。
 * 建单时按「项目当前版本 → 目标版本」的版本区间从迁移档案
 * （{@code sys_upgrade_migration_archive}）生成核对清单并快照；逐条签核后
 * 状态机顺位推进，验收通过才把目标版本回写到项目台账。</p>
 */
public interface UpgradeGovernanceService {

    /** 项目台账列表（可按编码/名称关键字、状态过滤），带偏差登记条数。 */
    List<UpgradeProjectView> listProjects(String keyword, String status);

    /** 新建项目。 */
    UpgradeProjectView createProject(UpgradeProjectSaveRequest request);

    /** 编辑项目。 */
    UpgradeProjectView updateProject(Long id, UpgradeProjectSaveRequest request);

    /** 删除项目（存在进行中的升级工单时拒绝），连同其偏差登记一并逻辑删除。 */
    void deleteProject(Long id);

    /** 项目偏差登记列表。 */
    List<UpgradeDeviationView> listDeviations(Long projectId);

    /** 新增项目偏差登记。 */
    UpgradeDeviationView addDeviation(Long projectId, UpgradeDeviationSaveRequest request);

    /** 删除项目偏差登记。 */
    void deleteDeviation(Long projectId, Long deviationId);

    /** 升级工单列表（可按项目、状态过滤），带清单条数统计。 */
    List<UpgradeOrderView> listOrders(Long projectId, String status);

    /** 升级工单详情：工单 + 核对清单明细 + 项目当前偏差登记。 */
    UpgradeOrderDetailView detailOrder(Long id);

    /** 新建升级工单：按版本区间从迁移档案生成核对清单。 */
    UpgradeOrderDetailView createOrder(UpgradeOrderCreateRequest request);

    /** 签核核对清单中的一条（仅 CHECKLIST_PENDING 状态可签核）。 */
    UpgradeOrderDetailView checkItem(Long orderId, Long itemId, UpgradeOrderItemCheckRequest request);

    /** 顺位推进工单状态（核对完成 → 回放验证 → 已执行 → 已验收）。 */
    UpgradeOrderDetailView advanceOrder(Long orderId);

    /** 取消工单（终态不可取消）。 */
    UpgradeOrderDetailView cancelOrder(Long orderId);
}
