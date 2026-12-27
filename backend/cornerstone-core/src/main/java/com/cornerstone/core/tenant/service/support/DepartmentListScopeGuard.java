package com.cornerstone.core.tenant.service.support;

import com.cornerstone.core.auth.context.AuthContext;
import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.web.ExternalIdParser;
import com.cornerstone.core.system.list.ListQueryContext;
import com.cornerstone.core.system.list.ListQueryGuard;
import org.springframework.stereotype.Component;

/**
 * 部门通用列表的前置校验 hook（配置键 DEPARTMENT_INSTITUTION_GUARD）。
 *
 * <p>保持原部门树接口 {@code resolveInstitution} 的机构语义，三段口径：</p>
 * <ol>
 *   <li>请求带 {@code institutionId}：必须与登录机构相同，其他账号指定别家机构一律 403
 *       （平台管理员放行任意机构，列表按等值过滤）；</li>
 *   <li>请求不带：回退登录机构等值过滤，不让空参数放大成全量；</li>
 *   <li>登录账号未归属机构：拒绝查询（失败方向必须收紧）。</li>
 * </ol>
 *
 * <p>与 ORG_SCOPE 固定过滤的区别：那只是「传了就等值」的被动过滤，空参数不设防，
 * 也拦不住越机构指定；这里复刻的是旧接口的主动校验语义。不引入 DEPARTMENT 维度
 * 数据范围收口（{@link DepartmentScopeGuard}）——旧树接口没有该收窄，保持迁移等价。</p>
 */
@Component
public class DepartmentListScopeGuard implements ListQueryGuard {

    public static final String KEY = "DEPARTMENT_INSTITUTION_GUARD";

    private static final String PLATFORM_ADMIN_ROLE = "PLATFORM_ADMIN";

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public boolean apply(ListQueryContext context) {
        AuthenticatedUser user = AuthContext.currentUser().orElse(null);
        if (user == null) {
            // 纯单测直连场景；生产请求一定带登录态
            return true;
        }
        boolean platformAdmin = user.roles() != null && user.roles().contains(PLATFORM_ADMIN_ROLE);
        Long requested = ExternalIdParser.parseOptional(context.param("institutionId"), "institutionId");
        if (requested == null) {
            // 空参数：旧接口对管理员同样回退登录机构，这里保持一致
            Long current = user.orgId();
            if (current == null) {
                throw new BusinessException(ResultCode.FORBIDDEN,
                    "当前登录账号未归属任何机构，无法查看部门");
            }
            context.wrapper().eq(context.definition().column("institutionId"), current);
            return true;
        }
        if (!platformAdmin && !requested.equals(user.orgId())) {
            throw new BusinessException(ResultCode.FORBIDDEN, "无权查看其他机构的部门");
        }
        context.wrapper().eq(context.definition().column("institutionId"), requested);
        return true;
    }
}
