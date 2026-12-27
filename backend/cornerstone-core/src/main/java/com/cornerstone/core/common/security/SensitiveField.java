package com.cornerstone.core.common.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 字段级敏感标注：敏感字段的语义、落库方式与默认展示方式都声明在实体/DTO 字段上。
 *
 * <p>落库（{@link Storage#ENCRYPT}）由 {@link SensitiveStringTypeHandler} 在写库前做确定性加密、
 * 读库后解密，密文形如 {@code enc:v2:...}；同一明文得到同一密文，因此等值查询、唯一守卫列与
 * 联合索引都不用改语义。需要模糊查询的字段同时标 {@link #fuzzySearch()}=true，实体需提供
 * 与字段同名前缀的 {@code xxxSearch} JSON 伴生列，由 MetaObjectHandler 写入 HMAC 子串令牌，
 * 通用查询的 {@code contains}/关键字搜索改走 {@code JSON_CONTAINS}，不暴露明文也不暴露令牌。</p>
 *
 * <p>展示（{@link #display()}）是该字段在没有列表配置时的默认行为；通用列表可按列配置
 * {@code columns_json[].sensitiveDisplay} 覆盖。{@link Display#PLAIN} 仅对持有
 * {@code sensitive-reveal} 系统能力或平台管理员生效，其它登录用户仍按脱敏输出。</p>
 */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER})
public @interface SensitiveField {

    /** 字段对应的敏感数据类型，决定默认掩码规则。 */
    SensitiveType type() default SensitiveType.OTHER;

    /** 落库方式，缺省明文（不改变已有字段行为）。 */
    Storage storage() default Storage.PLAIN;

    /** 无列表配置时的默认展示方式，缺省脱敏。 */
    Display display() default Display.MASK;

    /** 是否生成模糊搜索令牌（仅 storage=ENCRYPT 时有效），需要实体提供 xxxSearch 伴生属性。 */
    boolean fuzzySearch() default false;

    /** 落库方式。 */
    enum Storage {
        /** 明文存储（默认） */
        PLAIN,
        /** 确定性 AES-GCM 加密后存储，读取时自动解密 */
        ENCRYPT
    }

    /** 展示方式。 */
    enum Display {
        /** 脱敏展示（如 138****5678） */
        MASK,
        /** 明文展示（需要 reveal 能力才真正下发明文，否则退化为 MASK） */
        PLAIN,
        /** 不展示（输出 null） */
        NEVER
    }
}
