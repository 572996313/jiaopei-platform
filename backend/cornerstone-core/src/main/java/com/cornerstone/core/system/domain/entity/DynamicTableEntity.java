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
 *
 * <p>对象类型两种：物理表（TABLE，走通用数据接口的增删改查）与只读视图
 * （VIEW_READONLY，只作为通用列表的零代码查询通道——列表配置把 query_table
 * 指向视图名即可，动态数据接口对视图一律拒绝）。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_dynamic_table")
@Schema(description = "动态单表登记")
public class DynamicTableEntity extends BaseEntity {

    /** 对象类型：物理表（动态数据接口读写） */
    public static final String KIND_TABLE = "TABLE";

    /** 对象类型：只读视图（仅通用列表查询，动态数据接口拒绝） */
    public static final String KIND_VIEW_READONLY = "VIEW_READONLY";

    @Schema(description = "表编码,接口路径使用,全局唯一,如 customer-follow",
        requiredMode = Schema.RequiredMode.REQUIRED)
    private String tableCode;

    @Schema(description = "物理表名,如 jp_customer_follow", requiredMode = Schema.RequiredMode.REQUIRED)
    private String physicalTable;

    @Schema(description = "对象类型(TABLE=物理表,VIEW_READONLY=只读视图)",
        allowableValues = {"TABLE", "VIEW_READONLY"})
    private String tableKind;

    @Schema(description = "显示名称,如 客户跟进", requiredMode = Schema.RequiredMode.REQUIRED)
    private String tableName;

    @Schema(description = "状态(active=启用,disabled=停用)", allowableValues = {"active", "disabled"})
    private String status;

    @Schema(description = "备注")
    private String remark;
}
