package com.cornerstone.core.system.domain.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.common.model.BaseEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 升级治理三期：检查规则（规则数据化）。
 *
 * <p>规则键与代码里的检查实现一一对应（见 {@code MigrationLintRules.RULE_*}），
 * 扫描器从本表读取启用规则：停用某条规则后扫描器跳过该检查（不计违规 / 不标破坏性）。
 * 内置 4 条规则由 V208 种子迁移植入（INSERT IGNORE，项目可就地改启停/名称/说明/备注，
 * 不覆盖）；页面只维护启停、名称、说明、严重度、排序与备注，不新增规则键。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_upgrade_rule")
@Schema(description = "升级治理-检查规则")
public class UpgradeRuleEntity extends BaseEntity {

    /** 严重度：阻断（计违规） */
    public static final String SEVERITY_BLOCK = "BLOCK";
    /** 严重度：提醒（不计违规，只标事实） */
    public static final String SEVERITY_WARN = "WARN";

    @Schema(description = "规则键(与代码检查实现一一对应)", requiredMode = Schema.RequiredMode.REQUIRED)
    private String ruleKey;

    @Schema(description = "规则名称", requiredMode = Schema.RequiredMode.REQUIRED)
    private String ruleName;

    @Schema(description = "规则说明")
    private String description;

    @Schema(description = "严重度(BLOCK=阻断计违规,WARN=提醒不计违规)",
        allowableValues = {"BLOCK", "WARN"}, requiredMode = Schema.RequiredMode.REQUIRED)
    private String severity;

    @Schema(description = "是否启用(停用后扫描器跳过该规则)", requiredMode = Schema.RequiredMode.REQUIRED)
    private Boolean enabled;

    @Schema(description = "排序")
    private Integer sortNo;

    @Schema(description = "备注")
    private String remark;
}
