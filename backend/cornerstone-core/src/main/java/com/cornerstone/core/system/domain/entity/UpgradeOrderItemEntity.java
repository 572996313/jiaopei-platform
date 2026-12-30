package com.cornerstone.core.system.domain.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.common.model.BaseEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 升级治理二期：升级工单核对清单明细——建单时按版本区间从迁移档案
 * （{@code sys_upgrade_migration_archive}）逐条快照生成，一条迁移一行。
 *
 * <p>核对结论 {@code check_result}：PENDING=待核对、CONFIRMED=已确认无风险、
 * RISKY=有风险需处理、WAIVED=摘出（本次升级不执行该迁移）。核对全部完成
 * （无 PENDING）才能把工单推进到 CHECKLIST_DONE。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_upgrade_order_item")
@Schema(description = "升级治理-升级工单核对清单明细")
public class UpgradeOrderItemEntity extends BaseEntity {

    public static final String RESULT_PENDING = "PENDING";
    public static final String RESULT_CONFIRMED = "CONFIRMED";
    public static final String RESULT_RISKY = "RISKY";
    public static final String RESULT_WAIVED = "WAIVED";

    @Schema(description = "所属工单ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long orderId;

    @Schema(description = "迁移轨道(app=应用业务,core=底座)")
    private String track;

    @Schema(description = "迁移版本号")
    private Integer version;

    @Schema(description = "迁移标题(建单时从档案快照)")
    private String title;

    @Schema(description = "迁移主分类(SEED/FIX/SEED_FIX/BREAK/DDL/DML)")
    private String category;

    @Schema(description = "涉及的种子表(逗号分隔)")
    private String seedTables;

    @Schema(description = "违规语句数(建单时快照)")
    private Integer violations;

    @Schema(description = "是否含破坏性DDL(建单时快照)")
    private Boolean destructive;

    @Schema(description = "核对结论(PENDING=待核对,CONFIRMED=已确认,RISKY=有风险,WAIVED=摘出)")
    private String checkResult;

    @Schema(description = "核对备注")
    private String checkNote;

    @Schema(description = "核对人ID")
    private Long checkedBy;

    @Schema(description = "核对时间")
    private LocalDateTime checkedAt;
}
