package com.cornerstone.core.system.service;

import com.cornerstone.core.auth.scope.RoleSchemeAssignment;
import com.cornerstone.core.auth.scope.RoleSchemeResolution;
import com.cornerstone.core.system.dto.RoleDataScopeDimensionView;
import com.cornerstone.core.system.dto.RoleDataScopeSchemeSaveRequest;
import com.cornerstone.core.system.dto.RoleDataScopeSchemeView;
import java.util.Collection;
import java.util.List;

/**
 * 角色数据范围方案：把「哪个端参与哪些维度」从代码判断变成可维护数据。
 *
 * <p>方案只决定参与哪些维度；「不限制」仍只属于内置 {@code PLATFORM_ADMIN}。
 * 角色显式挂方案优先，未挂时按「适用端 + 默认」解析，都没有则该角色不参与任何维度
 * （失败方向是收紧，不会放大范围）。</p>
 */
public interface RoleDataScopeSchemeService {

    /** 方案列表（含各自包含的维度）。 */
    List<RoleDataScopeSchemeView> list();

    /** 已注册的维度，供方案编辑页勾选。 */
    List<RoleDataScopeDimensionView> dimensions();

    /** 新建方案；仅平台管理员可调用。 */
    RoleDataScopeSchemeView create(RoleDataScopeSchemeSaveRequest request);

    /** 修改方案；方案编码创建后不可改，仅平台管理员可调用。 */
    RoleDataScopeSchemeView update(Long id, RoleDataScopeSchemeSaveRequest request);

    /** 删除方案；系统内置方案或仍被角色引用时拒绝。 */
    void delete(Long id);

    /** 角色当前生效方案（授权弹窗展示）。没有任何方案时返回历史兜底。 */
    RoleSchemeResolution resolveForRole(Long roleId);

    /** 指定方案用于授权弹窗预览；方案不存在时抛 400。 */
    RoleSchemeResolution describe(String schemeCode, Long roleId);

    /** 登录签发时按角色解析参与维度；多角色取并集。 */
    RoleSchemeAssignment resolveForRoles(Collection<Long> roleIds, String portal);

    /** 方案存在且启用。 */
    boolean existsActive(String schemeCode);
}
