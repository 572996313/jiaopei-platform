package com.cornerstone.core.system.domain.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.common.model.BaseEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 升级治理三期：巡检记录——一次巡检（定时或手动）的结果快照。
 *
 * <p>巡检由 {@code UpgradeSupervisionService} 实时对账计算（档案违规/破坏性、项目版本滞后、
 * 未闭环工单滞留与有风险清单、规则停用），发现项以 JSON 快照存 {@code findingsJson}，
 * 看板展示最近一次巡检与历史记录。巡检只读不写业务数据（只新增巡检记录本身）。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_upgrade_inspection")
@Schema(description = "升级治理-巡检记录")
public class UpgradeInspectionEntity extends BaseEntity {

    /** 触发方式：手动 */
    public static final String TRIGGER_MANUAL = "MANUAL";
    /** 触发方式：定时 */
    public static final String TRIGGER_SCHEDULED = "SCHEDULED";

    @Schema(description = "巡检时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime runAt;

    @Schema(description = "触发方式(MANUAL=手动,SCHEDULED=定时)",
        allowableValues = {"MANUAL", "SCHEDULED"}, requiredMode = Schema.RequiredMode.REQUIRED)
    private String triggerType;

    @Schema(description = "发现条数")
    private Integer findingCount;

    @Schema(description = "其中待关注(WARN)条数")
    private Integer warnCount;

    @Schema(description = "巡检摘要")
    private String summary;

    @Schema(description = "巡检发现快照(JSON数组)")
    private String findingsJson;
}
