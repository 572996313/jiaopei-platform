package com.cornerstone.core.common.security;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.apache.ibatis.reflection.MetaObject;

/**
 * 敏感加密字段写库前填充模糊搜索令牌：
 * 字段标 {@link SensitiveField}(storage=ENCRYPT, fuzzySearch=true) 时，实体的
 * {@code 字段名 + Search} JSON 伴生属性会被写入 HMAC 子串令牌数组，
 * 通用查询的 contains / 关键字搜索即可走 {@code JSON_CONTAINS}。
 *
 * <p>令牌从解密后的明文计算：调用方传实体时通常是明文，若误传已加密值也先解出明文；
 * 字段值为 null 时保持伴生列不动（若伴生属性声明了 updateStrategy=ALWAYS 则同步清空）。</p>
 */
public class SensitiveFieldMetaObjectHandler implements MetaObjectHandler {

    private final ConcurrentMap<Class<?>, List<Binding>> cache = new ConcurrentHashMap<>();

    @Override
    public void insertFill(MetaObject metaObject) {
        fillTokens(metaObject);
    }

    @Override
    public void updateFill(MetaObject metaObject) {
        fillTokens(metaObject);
    }

    private void fillTokens(MetaObject metaObject) {
        if (metaObject == null) {
            return;
        }
        Object original = metaObject.getOriginalObject();
        if (original == null) {
            return;
        }
        for (Binding binding : bindings(original.getClass())) {
            String token = null;
            Object raw = metaObject.getValue(binding.property());
            if (raw instanceof String text && !text.isEmpty()) {
                String plain = SensitiveCipher.current().decrypt(text);
                token = SensitiveCipher.current().searchTokensJson(plain);
            }
            if (token != null || binding.clearOnNullUpdate()) {
                metaObject.setValue(binding.tokenProperty(), token);
            }
        }
    }

    private List<Binding> bindings(Class<?> entityClass) {
        return cache.computeIfAbsent(entityClass, this::scan);
    }

    private List<Binding> scan(Class<?> entityClass) {
        List<Binding> result = new ArrayList<>();
        for (Class<?> current = entityClass; current != null && current != Object.class;
             current = current.getSuperclass()) {
            for (Field field : current.getDeclaredFields()) {
                SensitiveField sensitive = field.getAnnotation(SensitiveField.class);
                if (sensitive == null
                    || sensitive.storage() != SensitiveField.Storage.ENCRYPT
                    || !sensitive.fuzzySearch()) {
                    continue;
                }
                String tokenProperty = field.getName() + "Search";
                Field tokenField = findField(entityClass, tokenProperty);
                if (tokenField == null) {
                    throw new IllegalStateException("实体 " + entityClass.getName() + " 字段 "
                        + field.getName() + " 标记了敏感模糊搜索，但缺少伴生属性 " + tokenProperty);
                }
                boolean always = field.getAnnotation(TableField.class) != null
                    && field.getAnnotation(TableField.class).updateStrategy() == FieldStrategy.ALWAYS
                    || tokenField.getAnnotation(TableField.class) != null
                    && tokenField.getAnnotation(TableField.class).updateStrategy() == FieldStrategy.ALWAYS;
                result.add(new Binding(field.getName(), tokenProperty, always));
            }
        }
        return List.copyOf(result);
    }

    private Field findField(Class<?> type, String name) {
        for (Class<?> current = type; current != null && current != Object.class;
             current = current.getSuperclass()) {
            try {
                return current.getDeclaredField(name);
            } catch (NoSuchFieldException ignored) {
                // 继续向父类查找
            }
        }
        return null;
    }

    private record Binding(String property, String tokenProperty, boolean clearOnNullUpdate) {
    }
}
