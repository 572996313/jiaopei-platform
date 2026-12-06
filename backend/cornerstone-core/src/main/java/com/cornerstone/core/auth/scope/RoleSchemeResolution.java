package com.cornerstone.core.auth.scope;

import java.util.List;

/**
 * 某角色当前生效的数据范围方案（用于授权界面展示与保存校验）。
 *
 * @param schemeCode    生效方案编码；null 表示系统里还没有任何方案
 * @param schemeLabel   方案名称
 * @param schemeHint    给管理员看的说明
 * @param inherited     true=角色未显式挂方案，按端默认解析
 * @param dimensionKeys 该方案包含的维度；{@code legacyAll=true} 时无意义
 * @param legacyAll     true=一个方案都没有（历史/未迁移部署），按「管理后台全部维度」兜底
 */
public record RoleSchemeResolution(
    String schemeCode,
    String schemeLabel,
    String schemeHint,
    boolean inherited,
    List<String> dimensionKeys,
    boolean legacyAll
) {

    /** 历史兜底：没有方案表数据时保持升级前的行为。 */
    public static RoleSchemeResolution legacy() {
        return new RoleSchemeResolution(null, "历史默认方案", "未配置数据范围方案，按历史口径：管理后台参与全部维度。",
            true, List.of(), true);
    }

    /** 该维度是否参与本方案；legacyAll 时全部参与。 */
    public boolean applies(String dimensionKey) {
        return legacyAll || (dimensionKeys != null && dimensionKeys.contains(dimensionKey));
    }
}
