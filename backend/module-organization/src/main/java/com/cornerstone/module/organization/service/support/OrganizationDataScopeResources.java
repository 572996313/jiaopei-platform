package com.cornerstone.module.organization.service.support;

/**
 * 组织与场地模块的数据范围资源键常量。
 *
 * <p>资源到维度、列与收窄方式的绑定统一在「数据范围配置」页面维护（默认值由迁移脚本初始化），
 * 代码只保留资源键常量供注解与显式入口引用。</p>
 */
public final class OrganizationDataScopeResources {

    /** 校区列表/校区选择等共用同一张表。 */
    public static final String CAMPUS = "jp_campus";
    /** 教室按所属校区收窄；表本身没有机构列，机构范围由校区关系保证。 */
    public static final String CLASSROOM = "jp_classroom";
    /** 时段模板的校区列可空，NULL 表示机构级模板。 */
    public static final String TIME_SLOT_TEMPLATE = "jp_time_slot_template";
    /** 节次明细带机构列与可空校区列。 */
    public static final String TIME_SLOT = "jp_time_slot";

    private OrganizationDataScopeResources() {
    }
}
