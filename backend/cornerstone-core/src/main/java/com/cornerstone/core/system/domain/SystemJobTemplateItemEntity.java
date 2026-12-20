package com.cornerstone.core.system.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.common.model.BaseEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 岗位模板条目：模板包含的页面/菜单节点或页面功能。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_job_template_item")
@Schema(description = "岗位模板条目")
public class SystemJobTemplateItemEntity extends BaseEntity {

    public static final String TYPE_MENU = "menu";
    public static final String TYPE_FEATURE = "feature";

    @Schema(description = "模板ID")
    private Long templateId;

    @Schema(description = "条目类型 menu=页面/菜单节点,feature=页面功能")
    private String itemType;

    @Schema(description = "条目ID(sys_menu.id 或 sys_feature.id)")
    private Long itemId;
}
