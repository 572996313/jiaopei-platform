package com.cornerstone.core.tenant.dto;

/**
 * 组织下拉选项。只带下拉与回显需要的字段，不把联系人、电话、地址等资料带进下拉载荷。
 */
public record InstitutionOptionView(
    Long id,
    String orgCode,
    String orgName
) {
}
