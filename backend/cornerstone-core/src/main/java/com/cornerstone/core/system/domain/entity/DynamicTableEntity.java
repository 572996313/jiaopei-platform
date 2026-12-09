package com.cornerstone.core.system.domain.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.common.model.BaseEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 动态单表登记：把「管理员先建好的物理表」纳入通用单表 CRUD 接口。
 *
 * <p>本表只存 tableCode 到物理表名的映射；业务字段由接口运行期读
 * INFORMATION_SCHEMA.COLUMNS 得到，不在这里维护，避免元数据两头漂移。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_dynamic_table")
@Schema(description = "动态单表登记")
public class DynamicTableEntity extends BaseEntity {

    @Schema(description = "表编码,接口路径使用,全局唯一,如 customer-follow",
        requiredMode = Schema.RequiredMode.REQUIRED)
    private String tableCode;

    @Schema(description = "物理表名,如 jp_customer_follow", requiredMode = Schema.RequiredMode.REQUIRED)
    private String physicalTable;

    @Schema(description = "显示名称,如 客户跟进", requiredMode = Schema.RequiredMode.REQUIRED)
    private String tableName;

    @Schema(description = "状态(active=启用,disabled=停用)", allowableValues = {"active", "disabled"})
    private String status;

    @Schema(description = "备注")
    private String remark;
}
