package com.cornerstone.core.tenant.domain;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.common.model.BaseEntity;
import com.cornerstone.core.common.model.QueryField;
import com.cornerstone.core.common.security.SensitiveField;
import com.cornerstone.core.common.security.SensitiveStringTypeHandler;
import com.cornerstone.core.common.security.SensitiveType;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.time.LocalDate;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "sys_institution", autoResultMap = true)
public class InstitutionEntity extends BaseEntity {

    /** 上级机构ID；null = 顶级组织。组树字段，不开放为查询/排序列 */
    @QueryField(ignore = true)
    private Long parentId;
    /** 组织物化路径，形如 /1001/1002/；子树查询按前缀匹配（守卫专用列，不开放给客户端） */
    @QueryField(ignore = true)
    private String orgPath;
    /** 组织层级，顶级 = 1 */
    private Integer orgLevel;
    /** 组织类型：GROUP 集团 / COMPANY 企业 / BRANCH 分支机构 */
    private String orgType;
    /** 同级排序 */
    private Integer sortNo;

    /** 编码参与关键字模糊搜索 */
    @QueryField(keyword = true)
    private String orgCode;
    /** 名称参与关键字模糊搜索 */
    @QueryField(keyword = true)
    private String orgName;
    private String shortName;
    private String contactName;
    @SensitiveField(type = SensitiveType.PHONE, storage = SensitiveField.Storage.ENCRYPT,
        display = SensitiveField.Display.PLAIN, fuzzySearch = true)
    @TableField(value = "contact_phone", typeHandler = SensitiveStringTypeHandler.class)
    private String contactPhone;
    @JsonIgnore
    @QueryField(ignore = true)
    @TableField(value = "contact_phone_search", fill = FieldFill.INSERT_UPDATE)
    private String contactPhoneSearch;
    private String provinceCode;
    private String cityCode;
    private String districtCode;
    private String address;
    private String timezone;
    private String status;
    private LocalDate openedAt;
    private String remark;
}
