package com.cornerstone.core.auth.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.common.model.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 角色数据范围方案：声明某个端默认参与哪些数据范围维度。
 *
 * <p>方案只回答「参与哪些维度」，不回答「能不能看全部」——平台管理员的不受限
 * 仍由代码常量判定，不通过本表配置。角色可显式挂方案（{@code sys_role.data_scope_scheme}），
 * 未挂时按 {@code appliesPortal + isDefault} 解析端默认方案。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_role_data_scope_scheme")
public class RoleDataScopeSchemeEntity extends BaseEntity {

    /** 方案编码，创建后不可修改 */
    private String schemeCode;
    private String schemeName;
    /** 适用端；null = 未单独配置的端兜底 */
    private String appliesPortal;
    /** 给管理员看的说明，会原样显示在角色授权弹窗 */
    private String schemeHint;
    /** 该端未显式指定方案时是否默认使用 */
    private Boolean isDefault;
    /** 系统内置方案：不允许删除 */
    private Boolean isSystem;
    private String status;
    private Integer sortOrder;
}
