package com.cornerstone.core.system.list;

import java.util.Map;

/**
 * 旧版列表接口的敏感字段明文查看提供者。
 *
 * <p>部分列表页仍走各自模块的旧分页/树接口（如 {@code /system/users/page}、
 * {@code /education/teachers/page}），这些资源没有配置通用查询表，无法复用
 * {@code QueryDefinition} 取行。由对应模块实现本接口，按与旧列表接口相同的
 * 机构/校区/班级/数据范围约束加载单行，保证小眼睛查看不会成为绕过范围的口子。</p>
 */
public interface LegacyListRevealProvider {

    /** 是否负责该列表资源编码。 */
    boolean supports(String resourceCode);

    /** 该资源返回的实体类型，用于校验字段上的 {@code @SensitiveField} 声明。 */
    Class<?> entityType(String resourceCode);

    /**
     * 按主键加载当前登录用户可见的一行；不可见或不存在返回 null。
     *
     * @param params 列表固定参数与查看请求透传参数（institutionId/status 等）
     */
    Object loadVisibleRow(String resourceCode, Long id, Map<String, String> params);
}
