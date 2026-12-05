package com.cornerstone.core.common.model;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * 分页查询参数基类,各域查询 DTO 继承后补充各自的筛选字段。
 */
@Schema(description = "分页查询参数")
public class PageQuery {

    @Schema(description = "页码,从 1 开始", defaultValue = "1")
    @Min(value = 1, message = "页码不能小于 1")
    private Integer page = 1;

    @Schema(description = "每页条数,1-100", defaultValue = "10")
    @Min(value = 1, message = "每页条数不能小于 1")
    @Max(value = 100, message = "每页条数不能超过 100")
    private Integer pageSize = 10;

    @Schema(description = "排序字段,取值见各接口说明;不传则用该接口的默认排序")
    private String sortField;

    @Schema(description = "排序方向(asc=升序,desc=降序),仅在 sortField 存在时生效,缺省 asc",
            allowableValues = {"asc", "desc"})
    private String sortOrder;

    /**
     * 可配置查询条件,JSON 数组字符串(不是数组参数,前端须 JSON.stringify 后整体传)。
     * 每项形如 {"field":"channel","op":"in","values":["referral"]},op 取值
     * eq/ne/gt/gte/lt/lte/contains/in;字段与操作符由各接口白名单决定
     * (服务端 FieldSpec 或实体 {@code @QueryField} 注解),未声明条件规格的接口忽略本参数。
     */
    @Schema(description = "可配置查询条件(JSON 数组字符串),仅声明了条件规格或实体注解的接口支持")
    private String conditions;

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

    public String getConditions() {
        return conditions;
    }

    public void setConditions(String conditions) {
        this.conditions = conditions;
    }
}
