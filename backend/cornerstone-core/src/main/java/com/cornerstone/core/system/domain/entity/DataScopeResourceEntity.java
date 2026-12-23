package com.cornerstone.core.system.domain.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.common.model.BaseEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 数据范围资源：业务表与动态表的行级数据范围维度绑定统一落在数据库。
 *
 * <p>资源键固定为物理表名；同一物理表只能有一条配置。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_data_scope_resource")
@Schema(description = "数据范围资源（页面配置）")
public class DataScopeResourceEntity extends BaseEntity {

    @Schema(description = "资源键（物理表名）", requiredMode = Schema.RequiredMode.REQUIRED)
    private String resourceKey;

    @Schema(description = "展示名称", requiredMode = Schema.RequiredMode.REQUIRED)
    private String label;

    @Schema(description = "动态表编码（业务表资源为空串）", requiredMode = Schema.RequiredMode.REQUIRED)
    private String tableCode;

    @Schema(description = "物理表名", requiredMode = Schema.RequiredMode.REQUIRED)
    private String physicalTable;
}
