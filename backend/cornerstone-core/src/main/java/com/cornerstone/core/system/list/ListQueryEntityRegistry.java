package com.cornerstone.core.system.list;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.model.QueryDefinition;
import com.cornerstone.core.common.status.CommonStatus;
import com.cornerstone.core.system.domain.entity.DynamicTableEntity;
import com.cornerstone.core.system.mapper.DynamicTableMapper;
import com.cornerstone.core.system.mapper.SchemaListQueryMapper;
import com.cornerstone.core.system.service.DynamicSchemaService;
import java.lang.reflect.Proxy;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.springframework.core.ResolvableType;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.stereotype.Component;

/**
 * 物理表名 → 查询能力的运行期注册表。
 *
 * <p>通用列表只允许查询已登记的表，绝不按配置里的类名做 Class.forName。两个来源：</p>
 * <ul>
 *   <li><b>实体通道</b>：扫描所有 BaseMapper Bean，表名来自实体 {@code @TableName}，
 *       查询能力来自 {@code QueryDefinition.open}；新增一张单表只需写实体 + Mapper；</li>
 *   <li><b>schema 通道（零代码）</b>：sys_dynamic_table 里登记为只读视图的条目，
 *       列清单来自 {@code DynamicSchemaService.viewColumns}（INFORMATION_SCHEMA），
 *       查询能力来自 {@code QueryDefinition.fromSchema}，取数走 SchemaListGateway，
 *       不需要任何 Java 实体。</li>
 * </ul>
 *
 * <p>安全闸门语义不变：能查什么由登记决定。sys_list_config 的编辑者不能给自己开新表，
 * 只读视图必须由管理员在动态表登记页先行登记（表编码/物理表名都校验过）。
 * schema 通道的列清单带 60 秒缓存（与 DynamicSchemaServiceImpl 同口径），
 * 改视图或改登记最迟一分钟生效。</p>
 */
@Component
public class ListQueryEntityRegistry {

    /** 只读视图登记缓存 TTL：60 秒足够新登记可见，又不至于每次请求都扫元数据 */
    private static final long VIEW_CACHE_TTL_MILLIS = 60_000L;

    private final Map<String, Entry> entries;
    private final DynamicTableMapper dynamicTableMapper;
    private final SchemaListQueryMapper schemaQueryMapper;
    private final DynamicSchemaService dynamicSchemaService;
    /** 只读视图登记缓存：值不存在（未登记/已停用）同样缓存，避免未注册表名反复打库 */
    private final ConcurrentMap<String, CachedView> viewCache = new ConcurrentHashMap<>();

    public ListQueryEntityRegistry(List<BaseMapper<?>> mappers,
                                   DynamicTableMapper dynamicTableMapper,
                                   SchemaListQueryMapper schemaQueryMapper,
                                   DynamicSchemaService dynamicSchemaService) {
        Map<String, Entry> byTable = new LinkedHashMap<>();
        if (mappers != null) {
            for (BaseMapper<?> mapper : mappers) {
                Class<?> entityType = resolveEntityType(mapper.getClass());
                if (entityType == null) {
                    continue;
                }
                TableName tableName = AnnotationUtils.findAnnotation(entityType, TableName.class);
                String table = tableName == null ? null : tableName.value();
                if (table == null || table.isBlank()) {
                    continue;
                }
                @SuppressWarnings("unchecked")
                BaseMapper<Object> typedMapper = (BaseMapper<Object>) mapper;
                @SuppressWarnings("unchecked")
                Class<Object> typedEntity = (Class<Object>) entityType;
                byTable.putIfAbsent(table.trim(), new Entry(table.trim(), typedEntity, typedMapper, null, null));
            }
        }
        this.entries = Map.copyOf(byTable);
        this.dynamicTableMapper = dynamicTableMapper;
        this.schemaQueryMapper = schemaQueryMapper;
        this.dynamicSchemaService = dynamicSchemaService;
    }

    public Entry require(String table) {
        Entry entry = entries.get(table);
        if (entry != null) {
            return entry;
        }
        return requireView(table);
    }

    /** 已注册的物理表名，供测试与诊断（只含实体通道，不含 schema 通道的只读视图）。 */
    public java.util.Set<String> tables() {
        return entries.keySet();
    }

    /**
     * schema 通道：实体注册未命中时查只读视图登记。
     * 未登记与已停用同口径拒绝（文案保持「未注册实体或 Mapper」——对配置编辑者来说
     * 两者都是不可查询）；dynamicTableMapper 缺失（单测注入 null）时直接拒绝。
     */
    private Entry requireView(String table) {
        long now = System.currentTimeMillis();
        CachedView cached = viewCache.get(table);
        if (cached != null && now - cached.loadedAt() < VIEW_CACHE_TTL_MILLIS) {
            return entryOf(table, cached);
        }
        synchronized (viewCache) {
            cached = viewCache.get(table);
            if (cached != null && System.currentTimeMillis() - cached.loadedAt()
                < VIEW_CACHE_TTL_MILLIS) {
                return entryOf(table, cached);
            }
            CachedView fresh = loadView(table);
            viewCache.put(table, fresh);
            return entryOf(table, fresh);
        }
    }

    private CachedView loadView(String table) {
        if (dynamicTableMapper == null || schemaQueryMapper == null || dynamicSchemaService == null) {
            return new CachedView(null, false, System.currentTimeMillis());
        }
        DynamicTableEntity registered = dynamicTableMapper.selectOne(
            new LambdaQueryWrapper<DynamicTableEntity>()
                .eq(DynamicTableEntity::getPhysicalTable, table)
                .eq(DynamicTableEntity::getTableKind, DynamicTableEntity.KIND_VIEW_READONLY));
        if (registered == null || !CommonStatus.ACTIVE.equals(registered.getStatus())) {
            return new CachedView(null, false, System.currentTimeMillis());
        }
        List<QueryDefinition.SchemaColumn> columns = dynamicSchemaService
            .viewColumns(registered.getPhysicalTable()).stream()
            .map(column -> new QueryDefinition.SchemaColumn(
                column.columnName(), column.dataType(), column.columnType()))
            .toList();
        // 视图缺 id、列名非法等结构问题在这里抛中文 400，每次请求都重新校验，
        // 不缓存失败结果——视图补上 id 列后一分钟内自愈
        return new CachedView(new Entry(registered.getPhysicalTable(), null, null, columns,
            new SchemaListGateway(schemaQueryMapper, registered.getPhysicalTable(), columns)),
            true, System.currentTimeMillis());
    }

    private Entry entryOf(String table, CachedView cached) {
        if (!cached.present() || cached.entry() == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "通用列表查询表未注册实体或 Mapper：" + table);
        }
        return cached.entry();
    }

    private record CachedView(Entry entry, boolean present, long loadedAt) {
    }

    /**
     * @param entityType    实体通道的实体类；schema 通道为 null
     * @param mapper        实体通道的 Mapper；schema 通道为 null
     * @param schemaColumns schema 通道的列清单事实；实体通道为 null
     * @param gateway       schema 通道的只读取数网关；实体通道为 null
     */
    public record Entry(String table, Class<Object> entityType, BaseMapper<Object> mapper,
                        List<QueryDefinition.SchemaColumn> schemaColumns,
                        SchemaListGateway gateway) {
    }

    private static Class<?> resolveEntityType(Class<?> mapperClass) {
        // MyBatis Mapper 通常是 JDK 动态代理：先看它直接实现的业务 Mapper 接口
        if (Proxy.isProxyClass(mapperClass)) {
            for (Class<?> candidate : mapperClass.getInterfaces()) {
                if (BaseMapper.class.isAssignableFrom(candidate)) {
                    Class<?> resolved = genericEntityType(candidate);
                    if (resolved != null) {
                        return resolved;
                    }
                }
            }
        }
        return genericEntityType(mapperClass);
    }

    private static Class<?> genericEntityType(Class<?> type) {
        try {
            ResolvableType resolvable = ResolvableType.forClass(type).as(BaseMapper.class);
            return resolvable.getGeneric(0).resolve();
        } catch (RuntimeException ignored) {
            return null;
        }
    }
}
