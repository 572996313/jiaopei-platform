package com.cornerstone.core.common.model;

/**
 * 列表查询的通用参数协议：筛选条件（conditions）与服务端排序
 * （sortField/sortOrder 或多列 sorts）。
 *
 * <p>分页接口的 {@link PageQuery} 与非分页全量数组接口的 {@link ConditionQuery} 都实现本接口，
 * 这样 {@link QueryDefinition#apply} 与 {@link PageSortSupport} 只需认一套参数，
 * 分页与全量两种模式的服务端排序行为完全一致。</p>
 */
public interface ListQuery {

    /** 可配置查询条件，JSON 数组字符串；字段白名单由各接口的查询定义决定 */
    String getConditions();

    /** 排序字段，取值见各接口说明；不传则走接口默认排序 */
    String getSortField();

    /** 排序方向（asc/desc），仅在 sortField 存在时生效，缺省 asc */
    String getSortOrder();

    /** 多列排序，JSON 数组字符串，优先于 sortField/sortOrder */
    String getSorts();
}
