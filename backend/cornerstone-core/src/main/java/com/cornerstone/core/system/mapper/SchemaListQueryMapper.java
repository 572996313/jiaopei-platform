package com.cornerstone.core.system.mapper;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * schema 驱动通用列表的取数 Mapper：只读视图查询的统一执行点。
 *
 * <p>SQL 里的表名与列清单只来自 {@code ListQueryEntityRegistry} 的登记事实
 * （sys_dynamic_table 登记的只读视图 + INFORMATION_SCHEMA 列清单），由
 * SchemaListGateway 校验后拼接；查询条件与排序全部经 {@code ew.customSqlSegment}
 * 渲染，wrapper 里的值以 #{} 占位绑定，请求侧字符串永远不直接进 SQL。</p>
 *
 * <p>不继承 BaseMapper——本 Mapper 没有实体，只执行登记事实给出的裸 SELECT；
 * 分页由 MyBatis-Plus 分页拦截器对带 Page 参数的方法统一处理（含 COUNT）。</p>
 */
public interface SchemaListQueryMapper {

    @Select("SELECT ${columns} FROM ${table} ${ew.customSqlSegment}")
    Page<Map<String, Object>> selectSchemaPage(Page<Map<String, Object>> page,
        @Param("table") String table, @Param("columns") String columns,
        @Param("ew") QueryWrapper<?> wrapper);

    @Select("SELECT ${columns} FROM ${table} ${ew.customSqlSegment}")
    List<Map<String, Object>> selectSchemaList(
        @Param("table") String table, @Param("columns") String columns,
        @Param("ew") QueryWrapper<?> wrapper);

    @Select("SELECT ${columns} FROM ${table} ${ew.customSqlSegment}")
    Map<String, Object> selectSchemaOne(
        @Param("table") String table, @Param("columns") String columns,
        @Param("ew") QueryWrapper<?> wrapper);
}
