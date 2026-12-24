package com.cornerstone.core.system.domain.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.common.model.BaseEntity;
import com.cornerstone.core.common.model.QueryField;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 可配置列表页的展示列与查询条件配置,前端通用列表组件按此渲染。
 *
 * <p>管理页的分页查询走 {@code QueryDefinition},可查/可排字段由下方 {@code @QueryField}
 * 声明:客户端字符串只当白名单键,未声明的字段查不了、排不了。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_list_config")
@Schema(description = "列表页配置")
public class ListConfigEntity extends BaseEntity {

    /** 默认按资源编码升序(与原全量列表的顺序一致),同一编码唯一,兜底稳定列走主键 */
    @Schema(description = "资源编码,列表页唯一标识,如 system-users", requiredMode = Schema.RequiredMode.REQUIRED)
    @QueryField(preset = QueryField.OpsPreset.TEXT, keyword = true,
        defaultSort = QueryField.SortOrder.ASC)
    private String resourceCode;

    @Schema(description = "资源名称,如 用户管理", requiredMode = Schema.RequiredMode.REQUIRED)
    @QueryField(preset = QueryField.OpsPreset.TEXT, keyword = true)
    private String resourceName;

    @Schema(description = "关联菜单编码(对应 sys_menu.menu_code,一个菜单可关联多条配置);为空表示未挂到任何菜单")
    private String menuCode;

    @Schema(description = "分页查询接口路径,如 /system/users/page", requiredMode = Schema.RequiredMode.REQUIRED)
    @QueryField(preset = QueryField.OpsPreset.TEXT)
    private String endpoint;

    @Schema(description = "通用查询物理表名;为空表示不走通用查询")
    @QueryField(preset = QueryField.OpsPreset.TEXT)
    private String queryTable;

    @Schema(description = "数据范围资源键;为空表示不做数据范围收窄")
    private String dataScopeResourceKey;

    @Schema(description = "通用查询元数据 JSON(固定过滤/默认排序/前置校验 hook/旧接口路径)")
    private String queryMetaJson;

    @Schema(description = "默认每页条数", requiredMode = Schema.RequiredMode.REQUIRED)
    @QueryField
    private Integer pageSize;

    @Schema(description = "列配置 JSON 数组", requiredMode = Schema.RequiredMode.REQUIRED)
    private String columnsJson;

    @Schema(description = "查询条件配置 JSON 数组", requiredMode = Schema.RequiredMode.REQUIRED)
    private String queryJson;

    @Schema(description = "按钮配置 JSON 数组,为空时前端回退插槽模式")
    private String actionsJson;

    @Schema(description = "弹窗表单配置 JSON(fields 数组),为空表示该资源未配置表单")
    private String formJson;

    @Schema(description = "页面壳配置 JSON(description/emptyText),页面标题取菜单名、条数由分页器承担,为空时前端回退默认壳")
    private String pageJson;

    @Schema(description = "弹窗壳配置 JSON(width/createTitle/editTitle/submitText/cancelText/createMessage/updateMessage/reloadAfterSubmit),为空时前端回退默认弹窗")
    private String dialogJson;

    @Schema(description = "通用 CRUD 配置 JSON(api/payload),为空时由宿主代码接管 CRUD")
    private String crudJson;

    @Schema(description = "状态(active=启用,disabled=停用)", allowableValues = {"active", "disabled"})
    @QueryField(preset = QueryField.OpsPreset.ENUM)
    private String status;

    @Schema(description = "备注")
    @QueryField(preset = QueryField.OpsPreset.KEYWORD, keyword = true)
    private String remark;
}
