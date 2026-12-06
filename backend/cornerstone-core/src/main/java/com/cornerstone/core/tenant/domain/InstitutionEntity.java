package com.cornerstone.core.tenant.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.common.model.BaseEntity;
import java.time.LocalDate;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_institution")
public class InstitutionEntity extends BaseEntity {

    /** 上级机构ID；null = 顶级组织 */
    private Long parentId;
    /** 组织物化路径，形如 /1001/1002/；子树查询按前缀匹配 */
    private String orgPath;
    /** 组织层级，顶级 = 1 */
    private Integer orgLevel;
    /** 组织类型：GROUP 集团 / COMPANY 企业 / BRANCH 分支机构 */
    private String orgType;
    /** 同级排序 */
    private Integer sortNo;

    private String orgCode;
    private String orgName;
    private String shortName;
    private String contactName;
    private String contactPhone;
    private String provinceCode;
    private String cityCode;
    private String districtCode;
    private String address;
    private String timezone;
    private String status;
    private LocalDate openedAt;
    private String remark;
}
