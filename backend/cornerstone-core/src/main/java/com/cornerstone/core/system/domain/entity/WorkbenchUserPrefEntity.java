package com.cornerstone.core.system.domain.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.common.model.BaseEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 用户工作台布局偏好：一人一工作台一条，存卡片顺序与隐藏项（按卡片键对齐）。
 * layout_json 形如 {"order":["today-lessons",...],"hidden":["..."]}，空串表示跟随管理员默认。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_workbench_user_pref")
@Schema(description = "用户工作台布局偏好")
public class WorkbenchUserPrefEntity extends BaseEntity {

    @Schema(description = "用户ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long userId;

    @Schema(description = "工作台编码", requiredMode = Schema.RequiredMode.REQUIRED)
    private String workbenchCode;

    @Schema(description = "布局 JSON(order/hidden)")
    private String layoutJson;
}
