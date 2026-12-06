package com.cornerstone.core.auth.scope;

import java.util.Collection;
import java.util.List;

/**
 * 数据范围维度（底座 SPI）：给角色授权界面提供可选档位、节点选项与保存前校验。
 * 实现由业务模块提供，core 不 import 任何业务包。
 *
 * <p>每个维度自己决定开放哪几档：例如校区维度只开放「全部/自定义」，
 * 组织维度开放「全部/企业及以下级/自定义」，部门维度六档全开。</p>
 */
public interface RoleDataScopeDimension {

    /** 维度标识，与 {@link RoleDataScopeResolver#dimensionKey()} 一致。 */
    String dimensionKey();

    /** 维度中文名，如「可访问校区」。 */
    String dimensionLabel();

    /**
     * 授权界面里的排列序号，小的在前。默认排在最后，
     * 业务模块按需覆写（组织 → 部门 → 校区）。
     */
    default int order() {
        return 100;
    }

    /** 该维度开放的档位，按界面展示顺序；至少包含 {@link DataScopeLevel#ALL}。 */
    List<RoleDataScopeLevel> levels();

    /** 当前机构下可展示/可选的节点。 */
    List<RoleDataScopeOption> options(Long institutionId);

    /**
     * 校验自定义档的保存值：必须属于该机构、未被删除，且业务上允许授权。
     * 不合法时直接抛 BusinessException（中文提示）。
     */
    void validate(Long institutionId, Collection<Long> values);
}
