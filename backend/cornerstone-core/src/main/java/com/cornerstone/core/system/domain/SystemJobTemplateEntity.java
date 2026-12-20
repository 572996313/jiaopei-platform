package com.cornerstone.core.system.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.common.model.BaseEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 岗位模板：一组「页面 + 功能 + 数据范围」的可复用配置。
 *
 * <p>模板是全局的（不按机构分），只保存页面、功能与不依赖具体节点的数据范围档位；
 * 内置模板由运行时引导器按模块贡献写入，业务人员可在「岗位模板」页新增与维护自己的模板。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_job_template")
@Schema(description = "岗位模板")
public class SystemJobTemplateEntity extends BaseEntity {

    @Schema(description = "模板编码(全局唯一)")
    private String templateCode;

    @Schema(description = "模板名称(岗位名称)")
    private String templateName;

    @Schema(description = "模板说明")
    private String description;

    @Schema(description = "是否内置模板(内置模板不允许删除)")
    private Boolean builtIn;

    @Schema(description = "排序号")
    private Integer sortNo;

    @Schema(description = "状态 active启用/disabled停用")
    private String status;

    @Schema(description = "备注")
    private String remark;
}
