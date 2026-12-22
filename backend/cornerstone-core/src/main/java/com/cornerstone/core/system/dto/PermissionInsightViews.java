package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * 权限洞察（页面权限档案 + 权限解释器）的展示视图集合。
 *
 * <p>只读聚合：页面入口（菜单授权）、按钮功能（页面功能授权）、行数据（数据范围守卫）
 * 三层在一处摊开，让管理员直接看到「这个页面被什么权限管着」「这个账号实际能看到什么」。</p>
 */
public final class PermissionInsightViews {

    private PermissionInsightViews() {
    }

    /** 页面权限档案（整站汇总）。 */
    @Schema(description = "页面权限档案")
    public record PermissionProfileView(
        @Schema(description = "页面档案，按侧边栏分组顺序") List<PageProfileView> pages,
        @Schema(description = "各数据范围维度的角色配置矩阵") List<DimensionConfigSummary> dimensions,
        @Schema(description = "未绑定任何页面功能的读接口（登录即可访问）") List<UnboundApiView> unboundReadApis,
        @Schema(description = "未绑定读接口总数") Integer unboundReadApiCount
    ) {
    }

    /** 单个页面的权限档案。 */
    @Schema(description = "页面权限档案条目")
    public record PageProfileView(
        @Schema(description = "菜单ID") Long menuId,
        @Schema(description = "菜单编码") String menuCode,
        @Schema(description = "页面名称") String menuName,
        @Schema(description = "路由路径") String path,
        @Schema(description = "所属分组名") String groupName,
        @Schema(description = "是否系统配置类页面") Boolean systemGroup,
        @Schema(description = "可见状态") Boolean visible,
        @Schema(description = "能进入该页面的角色名") List<String> roleNames,
        @Schema(description = "页面功能列表") List<PageFeatureView> features,
        @Schema(description = "是否已登记数据范围收窄情况") Boolean guardRegistered,
        @Schema(description = "收窄使用的维度标识") List<String> dimensionKeys,
        @Schema(description = "收口说明") String guardNote,
        @Schema(description = "接口声明的数据范围资源与字段绑定") List<PageDataScopeResourceView> dataScopeResources
    ) {
    }

    /** 页面关联接口声明的数据范围资源。 */
    @Schema(description = "页面数据范围资源")
    public record PageDataScopeResourceView(
        @Schema(description = "资源键（通常为表名）") String resourceKey,
        @Schema(description = "资源中文名") String label,
        @Schema(description = "接口声明模式集合（AUTO/EXPLICIT）") List<String> modes,
        @Schema(description = "维度字段绑定") List<DataScopeBindingView> bindings
    ) {
    }

    /** 资源上单个维度的字段绑定。 */
    @Schema(description = "数据范围字段绑定")
    public record DataScopeBindingView(
        @Schema(description = "维度标识") String dimensionKey,
        @Schema(description = "列名") String column,
        @Schema(description = "收窄模式") String mode,
        @Schema(description = "哨兵值（仅哨兵列模式）") Long sentinelValue
    ) {
    }

    /** 页面功能摘要。 */
    @Schema(description = "页面功能摘要")
    public record PageFeatureView(
        @Schema(description = "功能业务键") String featureKey,
        @Schema(description = "功能名称") String featureName,
        @Schema(description = "功能说明") String description,
        @Schema(description = "状态") String status,
        @Schema(description = "是否内置") Boolean builtIn,
        @Schema(description = "绑定接口数") Integer apiCount
    ) {
    }

    /** 数据范围维度 × 角色的配置矩阵。 */
    @Schema(description = "维度角色配置矩阵")
    public record DimensionConfigSummary(
        @Schema(description = "维度标识") String dimensionKey,
        @Schema(description = "维度名称") String dimensionLabel,
        @Schema(description = "各角色的配置档位；未配置为 null") List<RoleDimensionLevel> roleLevels
    ) {
    }

    /** 某角色在某维度上的配置档位。 */
    @Schema(description = "角色维度配置")
    public record RoleDimensionLevel(
        @Schema(description = "角色ID") Long roleId,
        @Schema(description = "角色编码") String roleCode,
        @Schema(description = "角色名称") String roleName,
        @Schema(description = "当前机构配置的档位；null=未配置") String level,
        @Schema(description = "档位中文名；未配置为「未配置」") String levelLabel
    ) {
    }

    /** 未绑定任何页面功能的读接口。 */
    @Schema(description = "未绑定读接口")
    public record UnboundApiView(
        @Schema(description = "HTTP 方法") String httpMethod,
        @Schema(description = "路径") String path,
        @Schema(description = "接口说明") String summary,
        @Schema(description = "所属模块") String moduleLabel
    ) {
    }

    /** 权限解释器结果：某账号在某页面的完整决策链。 */
    @Schema(description = "权限解释结果")
    public record PermissionExplainView(
        @Schema(description = "目标账号") ExplainUserView user,
        @Schema(description = "是否平台管理员（全部旁路）") Boolean platformAdmin,
        @Schema(description = "目标页面") ExplainPageView page,
        @Schema(description = "页面入口判定") ExplainEntryView entry,
        @Schema(description = "页面功能授予情况") List<ExplainFeatureView> features,
        @Schema(description = "页面声明的数据范围维度解析") List<ExplainDimensionView> dimensions,
        @Schema(description = "账号受限但页面未声明的维度") List<String> otherRestrictedDimensions,
        @Schema(description = "警告与说明") List<String> warnings
    ) {
    }

    /** 解释器目标账号摘要。 */
    @Schema(description = "解释目标账号")
    public record ExplainUserView(
        @Schema(description = "账号ID") Long userId,
        @Schema(description = "用户名") String username,
        @Schema(description = "显示名") String displayName,
        @Schema(description = "所属机构ID") Long orgId,
        @Schema(description = "所属机构名") String orgName,
        @Schema(description = "角色名") List<String> roleNames,
        @Schema(description = "角色编码") List<String> roleCodes
    ) {
    }

    /** 解释器目标页面摘要。 */
    @Schema(description = "解释目标页面")
    public record ExplainPageView(
        @Schema(description = "菜单ID") Long menuId,
        @Schema(description = "菜单编码") String menuCode,
        @Schema(description = "页面名称") String menuName,
        @Schema(description = "路由路径") String path
    ) {
    }

    /** 页面入口判定。 */
    @Schema(description = "页面入口判定")
    public record ExplainEntryView(
        @Schema(description = "能否进入页面") Boolean accessible,
        @Schema(description = "授予入口的角色名") List<String> grantedByRoleNames,
        @Schema(description = "入口被谁挡住：无角色授权/菜单停用等") String deniedReason
    ) {
    }

    /** 页面功能的授予情况。 */
    @Schema(description = "页面功能授予情况")
    public record ExplainFeatureView(
        @Schema(description = "功能名称") String featureName,
        @Schema(description = "功能说明") String description,
        @Schema(description = "是否已授予") Boolean granted,
        @Schema(description = "功能状态（停用的功能即使授予也不生效）") String status
    ) {
    }

    /** 单个维度的解释结果。 */
    @Schema(description = "维度解释结果")
    public record ExplainDimensionView(
        @Schema(description = "维度标识") String dimensionKey,
        @Schema(description = "维度名称") String dimensionLabel,
        @Schema(description = "页面是否声明受该维度收窄") Boolean declared,
        @Schema(description = "该维度是否对账号受限（false=不限制）") Boolean restricted,
        @Schema(description = "生效档位码；不限制为空") String level,
        @Schema(description = "档位中文名") String levelLabel,
        @Schema(description = "档位口径说明") String levelHint,
        @Schema(description = "白名单节点") List<ExplainValueView> values,
        @Schema(description = "参与该维度的角色名") List<String> participatingRoleNames,
        @Schema(description = "配置了该维度的角色名") List<String> configuredRoleNames,
        @Schema(description = "参与但未配置的角色名（会把整体放大成不限制）") List<String> unconfiguredRoleNames,
        @Schema(description = "动态档位（按业务关系现算）") Boolean dynamicRelated,
        @Schema(description = "按守卫同口径估算的可见行数") Long visibleRowCount,
        @Schema(description = "行数单位") String rowLabel,
        @Schema(description = "补充说明") String note
    ) {
    }

    /** 白名单节点（含名称）。 */
    @Schema(description = "白名单节点")
    public record ExplainValueView(
        @Schema(description = "节点ID") Long value,
        @Schema(description = "节点名称；查不到时显示 ID") String name
    ) {
    }
}
