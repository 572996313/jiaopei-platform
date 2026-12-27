package com.cornerstone.module.organization.domain.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.common.model.BaseEntity;
import com.cornerstone.core.common.model.QueryField;
import com.cornerstone.core.common.security.SensitiveField;
import com.cornerstone.core.common.security.SensitiveStringTypeHandler;
import com.cornerstone.core.common.security.SensitiveType;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "jp_campus", autoResultMap = true)
public class CampusEntity extends BaseEntity {

    private Long institutionId;
    private String campusCode;
    private String campusName;
    @Schema(description = "校区类型字典(campus_type:direct=直营,franchise=加盟,partner=合作)")
    private String campusType;
    @Schema(description = "联系电话(加密存储,支持模糊搜索)")
    @SensitiveField(type = SensitiveType.PHONE, storage = SensitiveField.Storage.ENCRYPT,
        display = SensitiveField.Display.PLAIN, fuzzySearch = true)
    @TableField(value = "phone", typeHandler = SensitiveStringTypeHandler.class)
    private String phone;

    @JsonIgnore
    @QueryField(ignore = true)
    @TableField(value = "phone_search", fill = FieldFill.INSERT_UPDATE)
    private String phoneSearch;
    private String principalName;
    private String provinceCode;
    private String cityCode;
    private String districtCode;
    private String address;
    private Integer capacityLimit;
    @Schema(description = "状态(active=启用,disabled=停用)", allowableValues = {"active", "disabled"})
    private String status;
    private LocalDate openedAt;
    private Integer sortNo;
    private String remark;
}
