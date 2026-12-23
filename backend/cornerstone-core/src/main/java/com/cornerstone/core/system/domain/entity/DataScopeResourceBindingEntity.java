package com.cornerstone.core.system.domain.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.common.model.BaseEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 数据范围资源上的维度绑定：维度 → 物理列 + 收窄方式。
 *
 * <p>同一资源同一维度只能有一条绑定；保存时整体物理删除旧绑定再插入。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_data_scope_resource_binding")
@Schema(description = "数据范围资源维度绑定")
public class DataScopeResourceBindingEntity extends BaseEntity {

    @Schema(description = "数据范围资源ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long resourceId;

    @Schema(description = "数据范围维度标识", requiredMode = Schema.RequiredMode.REQUIRED)
    private String dimensionKey;

    @Schema(description = "物理归属列名", requiredMode = Schema.RequiredMode.REQUIRED)
    private String columnName;

    @Schema(description = "收窄方式(DIRECT/INCLUDING_NULL/WITH_ALL_SENTINEL)",
        requiredMode = Schema.RequiredMode.REQUIRED)
    private String mode;

    @Schema(description = "哨兵值（仅哨兵列模式使用）")
    private Long sentinelValue;
}
