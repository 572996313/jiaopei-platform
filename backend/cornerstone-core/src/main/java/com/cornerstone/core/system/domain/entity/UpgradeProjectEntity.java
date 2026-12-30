package com.cornerstone.core.system.domain.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.common.model.BaseEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 升级治理二期：项目台账——登记一个要升级的项目及其当前迁移版本与偏差。
 *
 * <p>项目库离线，不直连探测；当前版本由人工按项目库 {@code flyway_schema_history}
 * 登记，升级工单验收通过时由服务回写。偏差台账（子表
 * {@code sys_upgrade_project_deviation}）记录项目上改过的表/配置/代码，
 * 是升级前核对 [SEED]/[FIX]/[BREAK] 清单的人工输入。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_upgrade_project")
@Schema(description = "升级治理-项目台账")
public class UpgradeProjectEntity extends BaseEntity {

    @Schema(description = "项目编码(全局唯一)", requiredMode = Schema.RequiredMode.REQUIRED)
    private String projectCode;

    @Schema(description = "项目名称", requiredMode = Schema.RequiredMode.REQUIRED)
    private String projectName;

    @Schema(description = "项目当前 app 轨迁移版本(0=未登记)")
    private Integer appVersion;

    @Schema(description = "项目当前 core 轨迁移版本(0=未登记)")
    private Integer coreVersion;

    @Schema(description = "最近一次升级验收时间")
    private LocalDateTime lastUpgradeAt;

    @Schema(description = "状态(active=启用,disabled=停用)", allowableValues = {"active", "disabled"})
    private String status;

    @Schema(description = "备注")
    private String remark;
}
