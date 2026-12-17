package com.cornerstone.core.common.model;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 非分页（全量数组响应）列表接口的通用查询参数。
 *
 * <p>分页接口的查询 DTO 继承 {@link PageQuery}，天然带 {@code conditions} 与排序参数；
 * 全量接口（{@code page_json.paged=false}）不翻页、排序由前端本地完成，此前只能给每个
 * 筛选字段单独写 {@code @RequestParam}。接上本类后，Controller 固定加一个
 * {@code ConditionQuery query} 参数，Service 里固定一行
 * {@code QueryConditionSupport.apply(wrapper, query.getConditions(), QUERY.conditionSpecs())}，
 * 之后再加普通列筛选只需要改列表配置 {@code query_json}，后端不用动代码。</p>
 *
 * <p>协议与分页接口的 {@code conditions} 完全一致（JSON 数组字符串，操作符
 * eq/ne/gt/gte/lt/lte/contains/in/isNull/isNotNull），前端打开
 * {@code page_json.queryConditions=true} 后由同一套 {@code buildConditions} 组装。</p>
 */
@Schema(description = "通用查询条件参数（非分页列表）")
public class ConditionQuery {

    /**
     * 可配置查询条件，JSON 数组字符串（不是数组参数，前端须 JSON.stringify 后整体传）。
     * 每项形如 {"field":"status","op":"eq","value":"active"}，字段白名单由各接口的
     * {@link QueryDefinition}（或显式 {@code FieldSpec}）决定；机构/校区等强制范围
     * 必须先由服务层守卫应用，conditions 只能收窄。
     */
    @Schema(description = "可配置查询条件(JSON 数组字符串)")
    private String conditions;

    public String getConditions() {
        return conditions;
    }

    public void setConditions(String conditions) {
        this.conditions = conditions;
    }
}
