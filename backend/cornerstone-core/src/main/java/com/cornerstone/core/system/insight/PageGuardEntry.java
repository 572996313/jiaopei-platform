package com.cornerstone.core.system.insight;

import java.util.Set;

/**
 * 页面守卫登记：声明一个管理后台页面的主查询受哪些数据范围维度收窄。
 *
 * <p>这是「页面权限档案」与「权限解释器」的事实源——数据范围守卫散在各业务服务的
 * 查询里，代码本身没有一处能回答「这个页面到底被哪些维度管着」，所以按页面显式登记。
 * 登记错漏会直接显示在权限洞察页面上，由管理员肉眼发现。</p>
 *
 * @param menuCode      页面菜单编码（sys_menu.menu_code）
 * @param dimensionKeys 收窄使用的维度标识（如 CAMPUS / CLASS）；空集 = 页面没有数据范围守卫，
 *                      仅靠页面入口与功能授权控制
 * @param note          中文说明：收口方式、特殊口径或未收窄的原因
 */
public record PageGuardEntry(
    String menuCode,
    Set<String> dimensionKeys,
    String note
) {
}
