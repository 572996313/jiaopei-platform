package com.cornerstone.core.auth.scope;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * 数据范围统一显式入口：按资源声明把全部维度条件追加到查询上。
 *
 * <p>业务 Service 不再逐个手写 {@code CampusScopeGuard.apply(...)}，
 * 而是声明资源键（如 {@code jp_campus}），由资源注册表决定要叠加哪些维度。
 * 角色策略仍从登录会话快照读取，这里不重新解析权限。</p>
 *
 * <p>后续 AUTO 拦截器会复用同一套资源声明与 {@link DataScopeDimensionApplier}；
 * 当前阶段先以显式调用落地，复杂语义（可空、哨兵、经关联推导）继续留在业务守卫里。</p>
 */
@Component("dataScopeApplier")
public class DataScopeApplier {

    private final DataScopeResourceRegistry registry;
    private final Map<String, DataScopeDimensionApplier> dimensionAppliers;

    public DataScopeApplier(DataScopeResourceRegistry registry,
                            List<DataScopeDimensionApplier> dimensionAppliers) {
        this.registry = registry;
        Map<String, DataScopeDimensionApplier> merged = new LinkedHashMap<>();
        if (dimensionAppliers != null) {
            for (DataScopeDimensionApplier applier : dimensionAppliers) {
                if (applier == null) {
                    continue;
                }
                DataScopeDimensionApplier previous = merged.putIfAbsent(applier.dimensionKey(), applier);
                if (previous != null) {
                    throw new IllegalStateException("数据范围维度执行器重复声明：" + applier.dimensionKey());
                }
            }
        }
        this.dimensionAppliers = Map.copyOf(merged);
    }

    /**
     * 按资源声明追加全部维度条件。
     *
     * @return 同一个 wrapper，便于链式调用
     */
    public <T> QueryWrapper<T> apply(QueryWrapper<T> wrapper, String resourceKey) {
        DataScopeResource resource = registry.require(resourceKey);
        for (DataScopeBinding binding : resource.bindings()) {
            requireApplier(resourceKey, binding.dimensionKey()).apply(wrapper, binding);
        }
        return wrapper;
    }

    /**
     * 生成资源全部维度的 SQL 条件片段（不限制的维度自动跳过）。
     *
     * <p>显式入口与拦截器共用同一份资源声明与维度执行器；列引用来自服务端声明，
     * 白名单 ID 来自登录快照（均为 Long），不存在客户端拼接面。</p>
     *
     * @param resourceKey 资源键，通常为表名
     * @param tableAlias  SQL 里的表别名；null/空串时不加前缀
     */
    public List<String> conditions(String resourceKey, String tableAlias) {
        return conditions(resourceKey, binding -> qualify(binding.column(), tableAlias));
    }

    /**
     * 生成可直接拼进原生 SQL 的条件片段：列名加反引号。
     *
     * <p>通用单表接口按物理表直接拼 SQL、没有表别名，页面配置的归属列可能是
     * MySQL 保留字（如 {@code order}），因此这里统一引用列名。</p>
     *
     * @param resourceKey 资源键，通常为表名
     */
    public List<String> quotedConditions(String resourceKey) {
        return conditions(resourceKey, binding -> quoteColumn(binding.column()));
    }

    private List<String> conditions(String resourceKey,
                                    Function<DataScopeBinding, String> columnResolver) {
        DataScopeResource resource = registry.require(resourceKey);
        List<String> result = new ArrayList<>();
        for (DataScopeBinding binding : resource.bindings()) {
            String condition = requireApplier(resourceKey, binding.dimensionKey())
                .toSqlCondition(columnResolver.apply(binding), binding);
            if (condition != null && !condition.isBlank()) {
                result.add(condition);
            }
        }
        return result;
    }

    private DataScopeDimensionApplier requireApplier(String resourceKey, String dimensionKey) {
        DataScopeDimensionApplier applier = dimensionAppliers.get(dimensionKey);
        if (applier == null) {
            throw new IllegalStateException("数据范围维度未注册执行器："
                + dimensionKey + "（资源 " + resourceKey + "）");
        }
        return applier;
    }

    /** 已注册执行器的维度，供页面配置选择。 */
    public List<String> dimensionKeys() {
        return List.copyOf(dimensionAppliers.keySet());
    }

    /** 该维度开放的收窄方式；维度未注册执行器时返回空列表。 */
    public List<DataScopeColumnMode> supportedModes(String dimensionKey) {
        DataScopeDimensionApplier applier = dimensionAppliers.get(dimensionKey);
        return applier == null ? List.of() : applier.supportedModes();
    }

    private String qualify(String column, String tableAlias) {
        if (tableAlias == null || tableAlias.isBlank() || column.contains(".")) {
            return column;
        }
        return tableAlias + "." + column;
    }

    private String quoteColumn(String column) {
        return Arrays.stream(column.split("\\."))
            .map(part -> "`" + part + "`")
            .collect(Collectors.joining("."));
    }
}
