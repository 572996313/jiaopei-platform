package com.cornerstone.core.auth.dto;

import com.cornerstone.core.common.security.SensitiveField;
import com.cornerstone.core.common.security.SensitiveType;
import java.time.LocalDateTime;
import java.util.List;

public record UserView(
    Long id,
    Long institutionId,
    Long departmentId,
    String username,
    String displayName,
    @SensitiveField(type = SensitiveType.PHONE, display = SensitiveField.Display.PLAIN)
    String phone,
    String status,
    Boolean passwordResetRequired,
    LocalDateTime lastLoginAt,
    String remark,
    List<Long> roleIds,
    List<String> roleCodes,
    /** 角色名称列表，与 roleCodes 一一对应；列表页展示给业务人员看的名字，编码只给管理员 */
    List<String> roleNames,
    /** 所属部门名称；未挂部门时为 null，供列表直接展示，免去前端再查一次 */
    String departmentName,
    /**
     * 注册来源(ADMIN/WECHAT_MINIAPP/INVITATION_CODE)。
     *
     * <p>用户管理页据此区分「后台账号」与「小程序账号」两个页签,并决定可用的行操作:
     * 小程序账号没有后台口令,「重置密码」等后台动作对它没有意义。</p>
     */
    String registerSource
) {
}
