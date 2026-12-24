package com.cornerstone.core.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "列表页配置创建请求")
public record ListConfigCreateRequest(
    @NotBlank(message = "资源编码不能为空")
    @Pattern(regexp = "^[a-z0-9][a-z0-9-]{1,62}$", message = "资源编码仅支持小写字母、数字和中划线,且以字母或数字开头")
    @Schema(description = "资源编码,列表页唯一标识,如 system-users") String resourceCode,

    @NotBlank(message = "资源名称不能为空") @Size(max = 64, message = "资源名称长度不能超过64个字符")
    @Schema(description = "资源名称,如 用户管理") String resourceName,

    @Size(max = 64, message = "关联菜单编码长度不能超过64个字符")
    @Schema(description = "关联菜单编码,对应 sys_menu.menu_code;为空表示不归类到任何菜单") String menuCode,

    @NotBlank(message = "接口路径不能为空") @Size(max = 128, message = "接口路径长度不能超过128个字符")
    @Schema(description = "分页查询接口路径,如 /system/users/page") String endpoint,

    @Size(max = 128, message = "通用查询表名长度不能超过128个字符")
    @Schema(description = "通用查询物理表名;为空表示不走通用查询") String queryTable,

    @Size(max = 128, message = "数据范围资源键长度不能超过128个字符")
    @Schema(description = "数据范围资源键;为空表示不做数据范围收窄") String dataScopeResourceKey,

    @Schema(description = "通用查询元数据 JSON(固定过滤/默认排序/前置校验 hook/旧接口路径)") String queryMetaJson,

    @NotNull(message = "默认每页条数不能为空") @Min(value = 1, message = "默认每页条数不能小于1") @Max(value = 1000, message = "默认每页条数不能超过1000")
    @Schema(description = "默认每页条数") Integer pageSize,

    @NotBlank(message = "列配置不能为空") @Schema(description = "列配置 JSON 数组") String columnsJson,

    @NotBlank(message = "查询条件配置不能为空") @Schema(description = "查询条件配置 JSON 数组") String queryJson,

    @Schema(description = "按钮配置 JSON 数组,为空时前端回退插槽模式") String actionsJson,

    @Schema(description = "弹窗表单配置 JSON(fields 数组),为空表示未配置表单") String formJson,

    @Schema(description = "页面壳配置 JSON(description/emptyText),页面标题取菜单名、条数由分页器承担,为空时前端回退默认壳") String pageJson,

    @Schema(description = "弹窗壳配置 JSON(width/createTitle/editTitle/submitText/cancelText/createMessage/updateMessage/reloadAfterSubmit),为空时前端回退默认弹窗") String dialogJson,

    @Schema(description = "通用 CRUD 配置 JSON(api/payload),为空时由宿主代码接管 CRUD") String crudJson,

    @NotBlank(message = "状态不能为空") @Size(max = 32, message = "状态长度不能超过32个字符")
    @Schema(description = "状态(active=启用,disabled=停用)", allowableValues = {"active", "disabled"}) String status,

    @Size(max = 500, message = "备注长度不能超过500个字符") @Schema(description = "备注") String remark
) {

    /** 兼容旧调用方：未配置通用查询元数据时补空。 */
    public ListConfigCreateRequest(String resourceCode, String resourceName, String menuCode,
                                   String endpoint, Integer pageSize, String columnsJson,
                                   String queryJson, String actionsJson, String formJson,
                                   String pageJson, String dialogJson, String crudJson,
                                   String status, String remark) {
        this(resourceCode, resourceName, menuCode, endpoint, null, null, null, pageSize,
            columnsJson, queryJson, actionsJson, formJson, pageJson, dialogJson, crudJson,
            status, remark);
    }
}
