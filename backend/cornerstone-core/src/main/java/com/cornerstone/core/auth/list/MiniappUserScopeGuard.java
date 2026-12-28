package com.cornerstone.core.auth.list;

import com.cornerstone.core.system.list.ListQueryContext;
import com.cornerstone.core.system.list.ListQueryGuard;
import com.cornerstone.core.tenant.service.support.DepartmentScopeGuard;
import com.cornerstone.core.tenant.service.support.OrgScopeGuard;
import org.springframework.stereotype.Component;

/**
 * 小程序账号通用列表的前置校验 hook（配置键 MINIAPP_USER_SCOPE_GUARD）。
 *
 * <p>小程序账号页（system-users-miniapp）与后台账号共用同一张 sys_user_account，
 * 旧接口 /system/users/page 对这套数据的语义是「注册来源等值 + 机构/部门数据范围」。
 * 切到通用列表后这些口径整体搬进本 hook，按旧实现逐条等价：</p>
 * <ol>
 *   <li>无条件追加 {@code register_source = 'WECHAT_MINIAPP'}——把收窄从「前端
 *       fixedParams 的约定」升级成后端权威过滤，伪造请求改参数也翻不出后台账号；</li>
 *   <li>{@link OrgScopeGuard#apply} 按登录会话的组织范围收窄归属机构列
 *       （平台管理员不追加）；</li>
 *   <li>配置了部门维度范围时 {@link DepartmentScopeGuard#apply} 叠加部门收口。</li>
 * </ol>
 *
 * <p>不读任何请求参数：客户端传什么都不影响这三条条件。sys_user_account 的
 * DEPARTMENT 维度需要机构/部门/归属人三列联动，资源列执行器模型表达不了，
 * 所以数据范围留在 hook 里而不是给通用列表配 dataScopeResourceKey。</p>
 */
@Component
public class MiniappUserScopeGuard implements ListQueryGuard {

    public static final String KEY = "MINIAPP_USER_SCOPE_GUARD";

    /** 与 UserAccountEntity.registerSource 的枚举口径一致，统一大写常量 */
    private static final String WECHAT_MINIAPP = "WECHAT_MINIAPP";

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public boolean apply(ListQueryContext context) {
        context.wrapper().eq(context.definition().column("registerSource"), WECHAT_MINIAPP);
        // 与旧分页接口 applyDataScope 同口径：组织维度恒收窄，部门维度配置了才收
        OrgScopeGuard.apply(context.wrapper(), context.definition().column("institutionId"));
        if (DepartmentScopeGuard.assignment() != null) {
            DepartmentScopeGuard.apply(context.wrapper(),
                context.definition().column("institutionId"),
                context.definition().column("departmentId"),
                context.definition().column("id"));
        }
        return true;
    }
}
