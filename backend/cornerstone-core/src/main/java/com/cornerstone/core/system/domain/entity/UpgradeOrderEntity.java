package com.cornerstone.core.system.domain.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.common.model.BaseEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 升级治理二期：升级工单——一次「项目从当前版本升到目标版本」的流程单据。
 *
 * <p>状态机（保留的工作流状态，非 CommonStatus）：
 * {@code CHECKLIST_PENDING → CHECKLIST_DONE → REPLAY_VERIFIED → EXECUTED → ACCEPTED}，
 * 任意非终态可 {@code CANCELLED}。顺序固定、跳步拒绝（由 Service 校验）；
 * 验收通过时回写项目台账的当前版本与最近升级时间。明细见
 * {@code sys_upgrade_order_item}（按版本区间从迁移档案生成的核对清单）。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_upgrade_order")
@Schema(description = "升级治理-升级工单")
public class UpgradeOrderEntity extends BaseEntity {

    public static final String STATUS_CHECKLIST_PENDING = "CHECKLIST_PENDING";
    public static final String STATUS_CHECKLIST_DONE = "CHECKLIST_DONE";
    public static final String STATUS_REPLAY_VERIFIED = "REPLAY_VERIFIED";
    public static final String STATUS_EXECUTED = "EXECUTED";
    public static final String STATUS_ACCEPTED = "ACCEPTED";
    public static final String STATUS_CANCELLED = "CANCELLED";

    @Schema(description = "项目ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long projectId;

    @Schema(description = "项目名称(建单时快照)")
    private String projectName;

    @Schema(description = "升级前 app 轨版本(建单时快照)")
    private Integer fromAppVersion;

    @Schema(description = "升级前 core 轨版本(建单时快照)")
    private Integer fromCoreVersion;

    @Schema(description = "目标 app 轨版本")
    private Integer targetAppVersion;

    @Schema(description = "目标 core 轨版本")
    private Integer targetCoreVersion;

    @Schema(description = "工单状态(CHECKLIST_PENDING=待核对,CHECKLIST_DONE=核对完成,"
        + "REPLAY_VERIFIED=回放已验证,EXECUTED=已执行,ACCEPTED=已验收,CANCELLED=已取消)")
    private String status;

    @Schema(description = "核对完成时间")
    private LocalDateTime checklistDoneAt;

    @Schema(description = "回放验证时间")
    private LocalDateTime replayVerifiedAt;

    @Schema(description = "执行时间")
    private LocalDateTime executedAt;

    @Schema(description = "验收时间")
    private LocalDateTime acceptedAt;

    @Schema(description = "取消时间")
    private LocalDateTime cancelledAt;

    @Schema(description = "备注")
    private String remark;
}
