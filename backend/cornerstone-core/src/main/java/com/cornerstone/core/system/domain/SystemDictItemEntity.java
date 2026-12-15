package com.cornerstone.core.system.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.common.model.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_dict_item")
public class SystemDictItemEntity extends BaseEntity {

    private Long typeId;
    private String itemCode;
    private String itemName;
    private String itemValue;
    private Integer sortNo;
    private String status;

    /** 标签颜色（primary/success/info/warning/danger），空表示该条目默认不渲染标签 */
    private String tagType;

    private String remark;
}
