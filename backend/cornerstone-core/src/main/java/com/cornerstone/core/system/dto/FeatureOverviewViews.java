package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * 功能视角的权限总览：页面 → 功能 → 绑定接口/持有角色。
 *
 * <p>与旧「权限码总览」的区别：主键从权限码换成页面功能，权限码只作为过渡信息
 * （{@code legacyPermissionCode}）展示，不再参与聚合。未绑定任何功能的写接口单独列出，
 * 它们是配置缺口。</p>
 */
public final class FeatureOverviewViews {

    private FeatureOverviewViews() {
    }

    @Schema(description = "功能视角权限总览")
    public record FeatureOverviewView(
        @Schema(description = "有功能的页面数") Integer pageCount,
        @Schema(description = "功能数（含停用）") Integer featureCount,
        @Schema(description = "已绑定接口数（通用列表资源按一个计）") Integer boundApiCount,
        @Schema(description = "未绑定任何功能的写接口数") Integer unboundWriteCount,
        @Schema(description = "角色功能授权行数") Integer roleGrantCount,
        @Schema(description = "功能清单，按页面分组顺序排列") List<FeatureOverviewItemView> features,
        @Schema(description = "未绑定任何功能的写接口") List<UnboundWriteApiView> unboundWriteApis
    ) {
    }

    @Schema(description = "功能条目")
    public record FeatureOverviewItemView(
        @Schema(description = "所属页面菜单ID") Long pageMenuId,
        @Schema(description = "所属页面编码") String menuCode,
        @Schema(description = "所属页面名称") String menuName,
        @Schema(description = "侧边栏分组名；系统能力页为「系统能力」") String groupName,
        @Schema(description = "所属页面是否对侧边栏可见") Boolean pageVisible,
        @Schema(description = "功能ID") Long featureId,
        @Schema(description = "功能键（按钮/表单按它判显隐）") String featureKey,
        @Schema(description = "功能名称") String featureName,
        @Schema(description = "功能说明") String description,
        @Schema(description = "是否内置功能") Boolean builtIn,
        @Schema(description = "是否敏感操作") Boolean sensitive,
        @Schema(description = "状态 active/disabled") String status,
        @Schema(description = "过渡期旧权限码；新功能为空") String legacyPermissionCode,
        @Schema(description = "绑定接口数") Integer apiCount,
        @Schema(description = "绑定的接口") List<FeatureBoundApiView> apis,
        @Schema(description = "持有该功能的启用角色") List<FeatureRoleRefView> roles
    ) {
    }

    @Schema(description = "功能绑定的接口")
    public record FeatureBoundApiView(
        @Schema(description = "接口处理器键；通用列表资源为 resource:{资源编码}") String handlerKey,
        @Schema(description = "HTTP 方法；资源绑定时为空") String httpMethod,
        @Schema(description = "请求路径；资源绑定时为空") String path,
        @Schema(description = "接口说明") String summary,
        @Schema(description = "是否写接口") Boolean write,
        @Schema(description = "所属模块") String moduleLabel,
        @Schema(description = "通用列表资源编码；普通接口为空") String resourceCode
    ) {
    }

    @Schema(description = "持有功能的角色")
    public record FeatureRoleRefView(
        @Schema(description = "角色ID") Long roleId,
        @Schema(description = "角色编码") String roleCode,
        @Schema(description = "角色名称") String roleName
    ) {
    }

    @Schema(description = "未绑定任何功能的写接口")
    public record UnboundWriteApiView(
        @Schema(description = "接口处理器键") String handlerKey,
        @Schema(description = "HTTP 方法") String httpMethod,
        @Schema(description = "请求路径") String path,
        @Schema(description = "接口说明") String summary,
        @Schema(description = "所属模块") String moduleLabel,
        @Schema(description = "接口声明但库中不存在的功能键；无声明时为空") String declaredFeatureKeys
    ) {
    }
}
