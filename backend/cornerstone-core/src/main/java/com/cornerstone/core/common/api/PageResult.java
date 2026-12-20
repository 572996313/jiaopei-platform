package com.cornerstone.core.common.api;

import com.baomidou.mybatisplus.core.metadata.IPage;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * 通用分页响应封装,配合 MyBatis-Plus 分页插件使用。
 *
 * @param records    当前页数据
 * @param total      总记录数
 * @param page       当前页码,从 1 开始
 * @param pageSize   每页条数
 * @param aggregates 聚合统计(键为请求的字段名,值为合计/平均值);未请求聚合时为 null,
 *                   序列化时按 non_null 策略整字段省略,不影响存量接口的响应形状
 */
@Schema(description = "通用分页响应")
public record PageResult<T>(
    @Schema(description = "当前页数据列表") List<T> records,
    @Schema(description = "总记录数") long total,
    @Schema(description = "当前页码,从 1 开始") long page,
    @Schema(description = "每页条数") long pageSize,
    @Schema(description = "聚合统计(按当前筛选条件统计全部记录),未请求时省略") Map<String, Object> aggregates) {

    /**
     * 不带聚合统计的分页响应(兼容存量调用方):aggregates 为 null,响应 JSON 中省略该字段。
     */
    public PageResult(List<T> records, long total, long page, long pageSize) {
        this(records, total, page, pageSize, null);
    }

    /**
     * 从 MyBatis-Plus 分页查询结果构造分页响应,records 为转换后的视图列表。
     */
    public static <T> PageResult<T> of(IPage<?> pageResult, List<T> records) {
        return new PageResult<>(records, pageResult.getTotal(), pageResult.getCurrent(), pageResult.getSize());
    }

    /**
     * 从 MyBatis-Plus 分页查询结果构造带聚合统计的分页响应。
     */
    public static <T> PageResult<T> of(IPage<?> pageResult, List<T> records, Map<String, Object> aggregates) {
        return new PageResult<>(records, pageResult.getTotal(), pageResult.getCurrent(), pageResult.getSize(),
            aggregates);
    }

    /**
     * 从 MyBatis-Plus 分页查询结果构造分页响应,记录经转换函数映射成视图
     * (如 {@code PageResult.of(page, this::toViews)}),收口"取 records 再转视图"的两段式样板。
     */
    public static <E, T> PageResult<T> of(IPage<E> pageResult, Function<E, T> converter) {
        return new PageResult<>(pageResult.getRecords().stream().map(converter).toList(),
            pageResult.getTotal(), pageResult.getCurrent(), pageResult.getSize());
    }
}
