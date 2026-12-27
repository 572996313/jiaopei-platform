package com.cornerstone.core.tenant.dto;

import com.cornerstone.core.common.security.SensitiveField;
import com.cornerstone.core.common.security.SensitiveType;
import java.util.List;

/**
 * 组织架构树节点。机构表升级为树后，页面按 parentId 组装，children 为空时前端按叶子处理。
 */
public record InstitutionTreeNodeView(
    Long id,
    Long parentId,
    String orgCode,
    String orgName,
    String shortName,
    String orgType,
    Integer orgLevel,
    Integer sortNo,
    String status,
    String contactName,
    @SensitiveField(type = SensitiveType.PHONE, display = SensitiveField.Display.PLAIN)
    String contactPhone,
    String address,
    String remark,
    List<InstitutionTreeNodeView> children
) {
}
