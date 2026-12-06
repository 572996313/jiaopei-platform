package com.cornerstone.core.system.service;

import com.cornerstone.core.auth.scope.RoleSchemeResolution;
import com.cornerstone.core.system.dto.RoleDataScopeUpdate;
import com.cornerstone.core.system.dto.RoleDataScopeView;
import java.util.List;

/**
 * 角色数据范围授权：底座只负责读写 {@code sys_role_data_scope}，
 * 维度选项与合法性校验由业务模块注册的 {@code RoleDataScopeDimension} 提供。
 */
public interface RoleDataScopeService {

    /** 读取角色在当前机构下的各维度范围；未装配任何维度时返回空列表。 */
    List<RoleDataScopeView> list(Long roleId, Long institutionId);

    /**
     * 读取角色在某方案预览下的维度范围；{@code schemeCode} 为空时按角色当前生效方案。
     * 用于授权弹窗切换方案后立即展示新方案包含的维度。
     */
    default List<RoleDataScopeView> list(Long roleId, Long institutionId, String schemeCode) {
        return list(roleId, institutionId);
    }

    /** 整组替换指定维度的范围；{@code updates == null} 表示不改动。 */
    void replace(Long roleId, Long institutionId, List<RoleDataScopeUpdate> updates);

    /** 角色当前生效方案；{@code schemeCode} 非空时按该方案预览。 */
    default RoleSchemeResolution describeScheme(Long roleId, String schemeCode) {
        return RoleSchemeResolution.legacy();
    }

    /**
     * 调整角色挂载的数据范围方案；{@code schemeCode} 为空白表示清空（跟随端默认）。
     * 方案变化后清理不再属于新方案的授权行，避免留下运行时永远读不到的脏行。
     */
    default void updateRoleScheme(Long roleId, String schemeCode) {
        // 旧实现/测试桩无需感知方案时保持为空操作
    }
}
