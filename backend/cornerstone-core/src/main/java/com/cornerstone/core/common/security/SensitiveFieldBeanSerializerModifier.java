package com.cornerstone.core.common.security;

import com.fasterxml.jackson.databind.BeanDescription;
import com.fasterxml.jackson.databind.SerializationConfig;
import com.fasterxml.jackson.databind.ser.BeanPropertyWriter;
import com.fasterxml.jackson.databind.ser.BeanSerializerModifier;
import java.lang.reflect.Field;
import java.util.List;

/**
 * 把实体/DTO 字段上的 {@link SensitiveField} 应用到 Jackson 序列化：为标了注解的属性
 * 挂上 {@link SensitiveFieldSerializer}，其余属性保持原样。
 */
public class SensitiveFieldBeanSerializerModifier extends BeanSerializerModifier {

    @Override
    public List<BeanPropertyWriter> changeProperties(SerializationConfig config,
                                                     BeanDescription beanDesc,
                                                     List<BeanPropertyWriter> beanProperties) {
        for (BeanPropertyWriter property : beanProperties) {
            SensitiveField annotation = findAnnotation(beanDesc.getBeanClass(), property);
            if (annotation != null) {
                property.assignSerializer(
                    new SensitiveFieldSerializer(property.getName(), annotation));
            }
        }
        return beanProperties;
    }

    private static SensitiveField findAnnotation(Class<?> beanClass, BeanPropertyWriter property) {
        if (property.getMember() != null) {
            SensitiveField onMember = property.getMember().getAnnotation(SensitiveField.class);
            if (onMember != null) {
                return onMember;
            }
        }
        Field field = findField(beanClass, property.getName());
        return field == null ? null : field.getAnnotation(SensitiveField.class);
    }

    private static Field findField(Class<?> type, String name) {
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
}
