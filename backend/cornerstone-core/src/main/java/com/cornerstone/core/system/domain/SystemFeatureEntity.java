package com.cornerstone.core.system.domain;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.common.model.BaseEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 页面功能：角色授权的最小单位，也是接口访问的授权单位。
 *
 * <p>功能由业务在「页面功能」页维护，不要求填写权限码。存量功能通过
 * {@code legacyPermissionCode} 平滑承接旧权限码，便于前端按钮与旧注解在过渡期继续工作。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_feature")
@Schema(description = "页面功能")
public class SystemFeatureEntity extends BaseEntity {

    @Schema(description = "所属页面菜单ID")
    private Long pageMenuId;

    @Schema(description = "功能业务键(全局唯一)")
    private String featureKey;

    @Schema(description = "功能名称")
    private String featureName;

    /** 可清空：编辑时把说明留空要真的写回 NULL */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    @Schema(description = "功能说明")
    private String description;

    /** 过渡字段：存量功能映射旧权限码；新功能为空，清空时也要写回 NULL */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    @Schema(description = "过渡用旧权限码")
    private String legacyPermissionCode;

    /**
     * 属性名不能叫 sensitive：MyBatis-Plus 在列名与属性名不一致时会生成
     * {@code sensitive_flag AS sensitive} 这类未加反引号的别名，而 sensitive 是
     * MySQL 8 关键字，查询会直接报语法错误。
     */
    @TableField("sensitive_flag")
    @Schema(description = "是否敏感操作")
    private Boolean sensitiveFlag;

    @Schema(description = "是否内置功能(内置功能不允许删除)")
    private Boolean builtIn;

    @Schema(description = "排序号")
    private Integer sortNo;

    @Schema(description = "状态(active=启用,disabled=停用)")
    private String status;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    @Schema(description = "备注")
    private String remark;
}