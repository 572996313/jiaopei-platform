package com.cornerstone.core.common.model;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * 分页查询参数基类,各域查询 DTO 继承后补充各自的筛选字段。
 */
@Schema(description = "分页查询参数")
public class PageQuery implements ListQuery {


    @Schema(description = "页码,从 1 开始", defaultValue = "1")
    @Min(value = 1, message = "页码不能小于 1")
    private Integer page = 1;

    @Schema(description = "每页条数,1-1000", defaultValue = "10")
    @Min(value = 1, message = "每页条数不能小于 1")
    @Max(value = 1000, message = "每页条数不能超过 1000")
    private Integer pageSize = 10;

    @Schema(description = "排序字段,取值见各接口说明;不传则用该接口的默认排序")
    private String sortField;

    @Schema(description = "排序方向(asc=升序,desc=降序),仅在 sortField 存在时生效,缺省 asc",
            allowableValues = {"asc", "desc"})
    private String sortOrder;

    /**
     * 多列排序,JSON 数组字符串(不是数组参数,前端须 JSON.stringify 后整体传),优先于
     * sortField/sortOrder。每项形如 {"field":"status","order":"asc"},按数组顺序生效;
     * 最多 5 列,字段与方向仍由各接口的排序白名单校验。
     * 只有单列时继续用 sortField/sortOrder 即可,兼容未升级的接口。
     */
    @Schema(description = "多列排序(JSON 数组字符串),优先于 sortField/sortOrder,最多 5 列")
    private String sorts;

    /**
     * 关键字参与匹配的字段,JSON 数组字符串(不是数组参数,前端须 JSON.stringify 后整体传)。
     * 只有实体上的 {@code @QueryField(keyword=true)} 字段能选,不传表示匹配全部候选字段;
     * 未接入注解式查询的接口忽略本参数。
     */
    @Schema(description = "关键字匹配字段(JSON 数组字符串),仅实体标注了 keyword=true 的字段可选")
    private String keywordFields;

    /**
     * 可配置查询条件,JSON 数组字符串(不是数组参数,前端须 JSON.stringify 后整体传)。
     * 每项形如 {"field":"channel","op":"in","values":["referral"]},op 取值
     * eq/ne/gt/gte/lt/lte/contains/in,以及不带值的 isNull/isNotNull;字段与操作符由各接口白名单决定
     * (服务端 FieldSpec 或实体 {@code @QueryField} 注解),未声明条件规格的接口忽略本参数。
     */
    @Schema(description = "可配置查询条件(JSON 数组字符串),仅声明了条件规格或实体注解的接口支持")
    private String conditions;

    /**
     * 聚合统计,JSON 数组字符串(不是数组参数,前端须 JSON.stringify 后整体传)。
     * 每项形如 {"field":"durationMs","op":"avg"},op 只支持 sum(合计)/avg(平均值);
     * 统计范围是当前筛选条件下的全部记录,与页码无关。字段须是实体属性名,
     * 配错字段或统计方式返回中文 400;未接入聚合的接口忽略本参数。
     */
    @Schema(description = "聚合统计(JSON 数组字符串),op 支持 sum/avg,按当前筛选条件统计全部记录")
    private String aggregates;

    /**
     * 转成 MyBatis-Plus 分页对象：与 {@code new Page<>(getPage(), getPageSize())} 等价,
     * 供 {@code mapper.selectPage(page(), wrapper)} 样板收口用。
     */
    public <T> Page<T> toPage() {
        return new Page<>(page, pageSize);
    }

    public Integer getPage() {
        return page;
    }

    public void setPage(Integer page) {
        this.page = page;
    }

    public Integer getPageSize() {
        return pageSize;
    }

    public void setPageSize(Integer pageSize) {
        this.pageSize = pageSize;
    }

    public String getSortField() {
        return sortField;
    }

    public void setSortField(String sortField) {
        this.sortField = sortField;
    }

    public String getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(String sortOrder) {
        this.sortOrder = sortOrder;
    }

    public String getSorts() {
        return sorts;
    }

    public void setSorts(String sorts) {
        this.sorts = sorts;
    }

    public String getConditions() {
        return conditions;
    }

    public void setConditions(String conditions) {
        this.conditions = conditions;
    }

    public String getKeywordFields() {
        return keywordFields;
    }

    public void setKeywordFields(String keywordFields) {
        this.keywordFields = keywordFields;
    }

    public String getAggregates() {
        return aggregates;
    }

    public void setAggregates(String aggregates) {
        this.aggregates = aggregates;
    }
}
