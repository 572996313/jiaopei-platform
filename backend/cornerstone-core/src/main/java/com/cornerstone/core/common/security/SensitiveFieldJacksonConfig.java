package com.cornerstone.core.common.security;

import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 敏感字段 Jackson 展示配置：仅注册到 Spring Boot 的 Web/业务 ObjectMapper，
 * 不触碰 Redis 专用的 ObjectMapper（见 RedisConfig）。
 */
@Configuration
public class SensitiveFieldJacksonConfig {

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer sensitiveFieldJacksonCustomizer() {
        return builder -> builder.postConfigurer(mapper -> mapper.setSerializerFactory(
            mapper.getSerializerFactory()
                .withSerializerModifier(new SensitiveFieldBeanSerializerModifier())));
    }
}
