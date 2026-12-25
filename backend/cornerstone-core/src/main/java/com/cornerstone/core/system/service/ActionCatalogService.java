package com.cornerstone.core.system.service;

import com.cornerstone.core.system.action.ActionDefinition;
import com.cornerstone.core.system.dto.ActionCatalogView;
import java.util.List;

/**
 * 页面动作目录：把各模块代码登记的"页面 → 动作"与 {@code sys_menu} 页面节点合并，
 * 供权限总览排查、页面功能播种使用。目录本身不存储授权。
 *
 * <p>2026-12 起菜单不再有 button 节点：动作不再绑定"承载授权的节点"，
 * 授权粒度统一由页面功能（{@code sys_feature}）承载。</p>
 */
public interface ActionCatalogService {

    /**
     * 查询动作目录。
     *
     * @param roleId 可选；传入时给每个动作标出 grantedByCsv，用于排查角色旧权限码的来源
     */
    ActionCatalogView catalog(Long roleId);

    /** 全部代码登记的定义，供缺口校验与测试使用 */
    List<ActionDefinition> allDefinitions();
}
