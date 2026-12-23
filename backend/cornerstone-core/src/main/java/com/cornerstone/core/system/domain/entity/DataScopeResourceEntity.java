package com.cornerstone.core.system.domain.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.common.model.BaseEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 页面配置的数据范围资源：把动态单表的行级数据范围声明落到数据库。
 *
 * <p>资源键固定为动态表的物理表名，与代码声明的资源同口径；同一物理表只能有一条配置。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_data_scope_resource")
@Schema(description = "数据范围资源（页面配置）")
public class DataScopeResourceEntity extends BaseEntity {

    @Schema(description = "资源键（固定为动态表物理表名）", requiredMode = Schema.RequiredMode.REQUIRED)
    private String resourceKey;

    @Schema(description = "展示名称", requiredMode = Schema.RequiredMode.REQUIRED)
    private String label;

    @Schema(description = "动态表编码", requiredMode = Schema.RequiredMode.REQUIRED)
    private String tableCode;

    @Schema(description = "动态表物理表名", requiredMode = Schema.RequiredMode.REQUIRED)
    private String physicalTable;
}
