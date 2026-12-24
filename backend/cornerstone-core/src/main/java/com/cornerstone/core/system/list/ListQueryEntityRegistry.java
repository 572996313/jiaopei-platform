package com.cornerstone.core.system.list;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import java.lang.reflect.Proxy;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.core.ResolvableType;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.stereotype.Component;

/**
 * 物理表名 → MyBatis-Plus Mapper/实体类 的运行期注册表。
 *
 * <p>通用列表只允许查询已注册实体对应的物理表，绝不按配置里的类名做 Class.forName；
 * 表名来自实体上的 {@code @TableName}，查询能力来自实体 {@code QueryDefinition.open}。
 * 新增一张单表只需写实体 + Mapper，无需再改这里。</p>
 */
@Component
public class ListQueryEntityRegistry {

    private final Map<String, Entry> entries;

    public ListQueryEntityRegistry(List<BaseMapper<?>> mappers) {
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
                byTable.putIfAbsent(table.trim(), new Entry(table.trim(), typedEntity, typedMapper));
            }
        }
        this.entries = Map.copyOf(byTable);
    }

    public Entry require(String table) {
        Entry entry = entries.get(table);
        if (entry == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "通用列表查询表未注册实体或 Mapper：" + table);
        }
        return entry;
    }

    /** 已注册的物理表名，供测试与诊断。 */
    public java.util.Set<String> tables() {
        return entries.keySet();
    }

    public record Entry(String table, Class<Object> entityType, BaseMapper<Object> mapper) {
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
