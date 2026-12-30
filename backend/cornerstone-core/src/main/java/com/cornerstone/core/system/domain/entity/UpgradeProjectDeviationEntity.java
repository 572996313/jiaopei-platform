package com.cornerstone.core.system.domain.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.common.model.BaseEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 升级治理二期：项目偏差登记——项目上对产品资产做过的手工改动（改过的表结构、
 * 改过的种子配置、fork 过的代码）。升级工单核对 [SEED]/[FIX]/[BREAK] 时必须逐条
 * 对照本台账，台账会漏记，但比没有强（schema 自动 diff 是后续补强项）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_upgrade_project_deviation")
@Schema(description = "升级治理-项目偏差登记")
public class UpgradeProjectDeviationEntity extends BaseEntity {

    /** 偏差类型：表结构 */
    public static final String TYPE_SCHEMA = "SCHEMA";
    /** 偏差类型：配置 */
    public static final String TYPE_CONFIG = "CONFIG";
    /** 偏差类型：代码 */
    public static final String TYPE_CODE = "CODE";

    @Schema(description = "所属项目ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long projectId;

    @Schema(description = "偏差类型(SCHEMA=表结构,CONFIG=配置,CODE=代码)",
        allowableValues = {"SCHEMA", "CONFIG", "CODE"}, requiredMode = Schema.RequiredMode.REQUIRED)
    private String deviationType;

    @Schema(description = "偏差对象(表名/配置项/模块名)", requiredMode = Schema.RequiredMode.REQUIRED)
    private String targetName;

    @Schema(description = "偏差说明(改了什么、为什么)")
    private String description;
}
