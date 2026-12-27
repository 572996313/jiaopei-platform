package com.cornerstone.core.common.security;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;
import java.io.IOException;

/**
 * {@link SensitiveField} 字段的展示序列化器：按「请求内列表覆盖 → 实体默认」决定脱敏/明文/隐藏。
 *
 * <p>列表配置显式写 PLAIN 时，只有平台管理员或持有 sensitive-reveal 功能才能拿到明文，
 * 否则退化为脱敏，避免管理员把 PLAIN 当成绕过权限的口子。没有列表覆盖时尊重实体声明的
 * 默认展示方式（详情/编辑接口默认不受列表配置影响）。</p>
 */
public class SensitiveFieldSerializer extends JsonSerializer<Object> {

    private final String property;
    private final SensitiveField annotation;

    public SensitiveFieldSerializer(String property, SensitiveField annotation) {
        this.property = property;
        this.annotation = annotation;
    }

    @Override
    public void serialize(Object value, JsonGenerator gen, SerializerProvider serializers)
        throws IOException {
        if (value == null) {
            gen.writeNull();
            return;
        }
        if (!(value instanceof String text)) {
            serializers.defaultSerializeValue(value, gen);
            return;
        }
        SensitiveField.Display override = SensitiveDisplayContext.override(property);
        SensitiveField.Display effective;
        if (override != null) {
            effective = override == SensitiveField.Display.PLAIN
                && !SensitiveRevealSupport.canRevealCurrentUser()
                ? SensitiveField.Display.MASK : override;
        } else {
            effective = annotation.display();
        }
        switch (effective) {
            case NEVER -> gen.writeNull();
            case PLAIN -> gen.writeString(text);
            case MASK -> gen.writeString(DataMasking.mask(text, annotation.type()));
        }
    }

    @Override
    public boolean isEmpty(SerializerProvider serializers, Object value) {
        return value == null || (value instanceof String text && text.isEmpty());
    }
}
