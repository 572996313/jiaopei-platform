package com.cornerstone.core.system.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.common.model.BaseEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 岗位模板数据范围：只保存不依赖具体节点的档位（如全部/本人关联）。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_job_template_scope")
@Schema(description = "岗位模板数据范围")
public class SystemJobTemplateScopeEntity extends BaseEntity {

    @Schema(description = "模板ID")
    private Long templateId;

    @Schema(description = "数据范围维度标识")
    private String dimensionKey;

    @Schema(description = "数据范围档位")
    private String scopeLevel;
}
