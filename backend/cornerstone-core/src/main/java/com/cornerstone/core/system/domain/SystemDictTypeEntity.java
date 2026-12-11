package com.cornerstone.core.system.domain;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.common.model.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_dict_type")
public class SystemDictTypeEntity extends BaseEntity {

    private String typeCode;
    private String typeName;
    /** 字典分类(展示文本,可空);置空时必须真正写回 NULL,故更新策略用 ALWAYS */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String category;
    private String status;
    private String remark;
}
