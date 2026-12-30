package com.cornerstone.core.system.upgrade;

import com.cornerstone.core.system.domain.entity.UpgradeInspectionEntity;
import com.cornerstone.core.system.dto.UpgradeInspectionView;
import com.cornerstone.core.system.service.UpgradeSupervisionService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 升级治理三期：每日定时巡检。
 *
 * <p>每天 08:00 跑一次实时对账并落一条巡检记录（trigger_type=SCHEDULED），看板展示最近一次
 * 巡检与历史。巡检只读对账、只新增巡检记录本身，不改任何业务数据；手动巡检入口在
 * 「监督看板」页（POST /api/system/upgrade-dashboard/inspections）。</p>
 */
@Slf4j
@Component
public class UpgradeInspectionJob {

    private final UpgradeSupervisionService supervisionService;

    public UpgradeInspectionJob(UpgradeSupervisionService supervisionService) {
        this.supervisionService = supervisionService;
    }

    @Scheduled(cron = "0 0 8 * * ?")
    public void dailyInspection() {
        try {
            UpgradeInspectionView result = supervisionService.runInspection(
                UpgradeInspectionEntity.TRIGGER_SCHEDULED);
            log.info("升级治理每日巡检完成：发现 {} 项，待关注 {} 项",
                result.findingCount(), result.warnCount());
        } catch (Exception e) {
            // 巡检表尚未建（迁移未执行的全新库/下游未升级）时跳过本轮，不能反过来影响定时线程
            log.warn("升级治理每日巡检跳过：{}", e.getMessage());
        }
    }
}
