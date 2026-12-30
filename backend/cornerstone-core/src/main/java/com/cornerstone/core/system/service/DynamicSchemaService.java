package com.cornerstone.core.system.service;

import com.cornerstone.core.system.dto.DynamicColumnView;
import com.cornerstone.core.system.dto.DynamicSchema;
import com.cornerstone.core.system.dto.DynamicTableAvailableView;
import java.util.List;
import java.util.Set;

/**
 * 动态表结构读取：物理表是否存在、必备列是否齐全、列类型与可读写能力。
 * 结果按物理表缓存 60 秒，登记变更时主动失效。
 */
public interface DynamicSchemaService {

    /**
     * 读取并校验物理表结构。
     *
     * @throws com.cornerstone.core.common.exception.BusinessException 物理表不存在或缺必备列
     */
    DynamicSchema schema(String physicalTable);

    /**
     * 读取任意物理表的字段结构（不做动态表 13 个系统列校验），供数据范围配置选择归属列。
     *
     * @throws com.cornerstone.core.common.exception.BusinessException 物理表不存在或没有任何字段
     */
    List<DynamicColumnView> columns(String physicalTable);

    /**
     * 读取只读视图的列清单：不做 13 系统列/主键校验，只要求视图存在、
     * 列名是普通标识符、带出 id 稳定键列（通用列表翻页稳定性依赖它）。
     *
     * @throws com.cornerstone.core.common.exception.BusinessException 视图不存在、
     *         列名非法或缺 id 列
     */
    List<DynamicColumnView> viewColumns(String physicalTable);

    /** 列出当前库里可登记的物理表与视图，并标记是否已登记、是否是视图。 */
    List<DynamicTableAvailableView> listTables(Set<String> registeredPhysicalTables);

    /** 登记变更后清掉该物理表的缓存。 */
    void evict(String physicalTable);
}
