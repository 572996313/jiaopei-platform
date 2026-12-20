package com.cornerstone.core.system.insight;

/**
 * 页面行数计数器 SPI：权限解释器用它回答「这个账号在这个页面实际能看到几行」。
 *
 * <p>实现按页面主查询的守卫口径计数（同样的机构/维度收窄），业务词汇（如「名学员」）
 * 留在业务模块的实现里，core 不感知具体页面含义。</p>
 */
public interface PageRowCounter {

    /** 页面菜单编码（sys_menu.menu_code）。 */
    String menuCode();

    /** 行数单位中文名，如「名学员」「个班级」。 */
    String rowLabel();

    /**
     * 按目标账号的解析结果计数。
     *
     * @return 行数；无法估算时返回 null（界面显示「未估算」）
     */
    Long count(DataScopeInsight insight);
}
