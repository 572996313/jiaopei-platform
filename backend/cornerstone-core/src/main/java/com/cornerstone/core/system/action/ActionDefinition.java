package com.cornerstone.core.system.action;

/**
 * 一个"页面动作"的代码侧登记。
 *
 * <p>目录只描述"界面上有哪些可授权动作、它们属于哪一页、依赖哪个旧权限码"，
 * 不存授权关系；授权仍然写 {@code sys_role_feature}（页面功能）。
 * 代码侧这层只负责把技术码翻译成客户能懂的中文按钮，并给页面功能播种。</p>
 *
 * <p>2026-12 起菜单不再有 button 节点：动作不再指向"承载授权的按钮节点"，
 * 授权粒度统一由页面功能（{@code sys_feature}）承载。</p>
 *
 * @param pageMenuCode   所属页面的 {@code sys_menu.menu_code}（页面必须存在且为 menu 类型）
 * @param actionKey      稳定业务键，与列表配置 {@code actions_json[].action}（及功能键）对齐
 * @param permissionCode 该动作依赖的旧权限码，仅用于过渡期派生前端权限与接口兜底；
 *                       {@code uiOnly=true} 时为 null
 * @param label          客户看到的中文按钮名
 * @param description    一句话说明，解释这个按钮会让用户做什么
 * @param uiOnly         纯前端动作（打开抽屉、展开统计等），不建功能、不绑权限码
 * @param sensitive      是否高危动作，界面用醒目样式标记
 * @param sortNo         同页内的展示顺序
 */
public record ActionDefinition(
    String pageMenuCode,
    String actionKey,
    String permissionCode,
    String label,
    String description,
    boolean uiOnly,
    boolean sensitive,
    int sortNo
) {
}
