package com.cornerstone.core.system.domain.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.common.model.BaseEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 工作台卡片：一张卡片 = 一种通用卡片类型 + 一份配置 JSON。
 * config_json 声明卡片类型专属 settings、取数方式 data（none/request/adapter）与入口 entry。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_workbench_card")
@Schema(description = "工作台卡片定义")
public class WorkbenchCardEntity extends BaseEntity {

    @Schema(description = "所属工作台ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long workbenchId;

    @Schema(description = "卡片键,同一工作台内唯一,用户布局按它对齐", requiredMode = Schema.RequiredMode.REQUIRED)
    private String cardKey;

    @Schema(description = "卡片名称(展示标题)", requiredMode = Schema.RequiredMode.REQUIRED)
    private String cardName;

    @Schema(description = "卡片类型(通用能力名:stat/list/timeline/links/kv/bar/line/pie)", requiredMode = Schema.RequiredMode.REQUIRED)
    private String cardType;

    @Schema(description = "宽度档(1=单列,2=双列,3=三列,full=整行)", allowableValues = {"1", "2", "3", "full"})
    private String span;

    @Schema(description = "卡片配置 JSON:settings/data/entry", requiredMode = Schema.RequiredMode.REQUIRED)
    private String configJson;

    @Schema(description = "排序号")
    private Integer sortNo;

    @Schema(description = "状态(active=启用,disabled=停用)", allowableValues = {"active", "disabled"})
    private String status;

    @Schema(description = "备注")
    private String remark;
}
