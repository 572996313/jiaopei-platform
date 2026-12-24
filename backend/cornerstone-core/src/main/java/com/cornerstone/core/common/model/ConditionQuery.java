package com.cornerstone.core.common.model;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 非分页（全量数组响应）列表接口的通用查询参数。
 *
 * <p>分页接口的查询 DTO 继承 {@link PageQuery}，天然带 {@code conditions} 与排序参数；
 * 全量接口（{@code page_json.paged=false}）不翻页，但排序与服务端协议保持一致：
 * 前端同样下发 {@code sortField/sortOrder} 或 {@code sorts}，Service 里固定一行
 * {@code QUERY.apply(wrapper, query)} 即可同时应用 conditions、客户端排序与默认序。
 * 普通列筛选只需改列表配置 {@code query_json}，后端不用动代码。</p>
 *
 * <p>协议与分页接口完全一致（{@code conditions} 是 JSON 数组字符串，操作符
 * eq/ne/gt/gte/lt/lte/contains/in/isNull/isNotNull；排序字段按各接口的白名单校验）。
 * 前端打开 {@code page_json.queryConditions=true} 后由同一套 {@code buildConditions} 组装。</p>
 */
@Schema(description = "通用查询参数（非分页列表）")
public class ConditionQuery implements ListQuery {

    /**
     * 可配置查询条件，JSON 数组字符串（不是数组参数，前端须 JSON.stringify 后整体传）。
     * 每项形如 {"field":"status","op":"eq","value":"active"}，字段白名单由各接口的
     * {@link QueryDefinition}（或显式 {@code FieldSpec}）决定；机构/校区等强制范围
     * 必须先由服务层守卫应用，conditions 只能收窄。
     */
    @Schema(description = "可配置查询条件(JSON 数组字符串)")
    private String conditions;

    @Schema(description = "排序字段,取值见各接口说明;不传则用该接口的默认排序")
    private String sortField;

    @Schema(description = "排序方向(asc=升序,desc=降序),仅在 sortField 存在时生效,缺省 asc",
            allowableValues = {"asc", "desc"})
    private String sortOrder;

    /**
     * 多列排序，JSON 数组字符串（不是数组参数，前端须 JSON.stringify 后整体传），优先于
     * sortField/sortOrder。每项形如 {"field":"status","order":"asc"}，按数组顺序生效；
     * 最多 5 列，字段与方向仍由各接口的排序白名单校验。
     */
    @Schema(description = "多列排序(JSON 数组字符串),优先于 sortField/sortOrder,最多 5 列")
    private String sorts;

    @Override
    public String getConditions() {
        return conditions;
    }

    public void setConditions(String conditions) {
        this.conditions = conditions;
    }

    @Override
    public String getSortField() {
        return sortField;
    }

    public void setSortField(String sortField) {
        this.sortField = sortField;
    }

    @Override
    public String getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(String sortOrder) {
        this.sortOrder = sortOrder;
    }

    @Override
    public String getSorts() {
        return sorts;
    }

    public void setSorts(String sorts) {
        this.sorts = sorts;
    }
}
