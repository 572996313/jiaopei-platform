package com.cornerstone.core.config;

import com.cornerstone.core.system.feature.FeaturePermissionInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** 注册按页面功能判权的 MVC 拦截器；认证自助接口不参与功能判定。 */
@Configuration
public class FeaturePermissionWebConfig implements WebMvcConfigurer {

    private final FeaturePermissionInterceptor featurePermissionInterceptor;

    public FeaturePermissionWebConfig(FeaturePermissionInterceptor featurePermissionInterceptor) {
        this.featurePermissionInterceptor = featurePermissionInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(featurePermissionInterceptor)
            .addPathPatterns("/api/**")
            .excludePathPatterns("/api/auth/**");
    }
}