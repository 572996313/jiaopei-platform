package com.cornerstone.core.system.service;

import com.cornerstone.core.common.api.PageResult;
import java.util.List;
import java.util.Map;

/**
 * 通用单表数据接口：按 tableCode 解析登记的物理表，用白名单列做分页、增删改与启停。
 *
 * <p>不属于具体业务：不写 Entity/Mapper，字段与类型全部来自运行期表结构。</p>
 */
public interface DynamicDataService {

    PageResult<Map<String, Object>> page(String tableCode, Map<String, String> params);

    Map<String, Object> getById(String tableCode, Long id);

    Map<String, Object> create(String tableCode, Map<String, Object> payload);

    Map<String, Object> update(String tableCode, Long id, Map<String, Object> payload);

    void delete(String tableCode, Long id);

    int batchDelete(String tableCode, List<String> ids);

    Map<String, Object> updateStatus(String tableCode, Long id, String status);
}
