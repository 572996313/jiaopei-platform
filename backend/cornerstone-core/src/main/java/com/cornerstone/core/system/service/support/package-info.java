/**
 * 通用单表接口的组装支撑：查询条件、取值转换、行归一化、表尾统计。
 *
 * <p>拆出来的是纯逻辑，不持有任何 Spring 依赖，做成静态工具类而不是 Bean：
 * 通用数据服务只需按职责调用，单测也能直接构造 JdbcTemplate 验证生成的 SQL。</p>
 */
@org.springframework.lang.NonNullApi
package com.cornerstone.core.system.service.support;
