package com.cornerstone.core.system.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.common.model.BaseEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 功能可访问的接口：一条记录 = 一个 HandlerMethod（控制器方法），不按 URL 通配。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_feature_api")
@Schema(description = "功能可访问接口")
public class SystemFeatureApiEntity extends BaseEntity {

    @Schema(description = "功能ID")
    private Long featureId;

    @Schema(description = "接口处理器键(全限定类名#方法名(参数类型))")
    private String handlerKey;

    @Schema(description = "列表资源编码(sys_list_config.resource_code)；普通接口为空串")
    private String resourceCode;
}