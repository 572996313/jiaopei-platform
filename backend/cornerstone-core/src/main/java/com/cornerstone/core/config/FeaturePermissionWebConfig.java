package com.cornerstone.core.config;

import com.cornerstone.core.auth.scope.DataScopeHandlerInterceptor;
import com.cornerstone.core.system.feature.FeaturePermissionInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** 注册按页面功能判权与数据范围声明绑定的 MVC 拦截器；认证自助接口不参与。 */
@Configuration
public class FeaturePermissionWebConfig implements WebMvcConfigurer {

    private final FeaturePermissionInterceptor featurePermissionInterceptor;
    private final DataScopeHandlerInterceptor dataScopeHandlerInterceptor;

    public FeaturePermissionWebConfig(FeaturePermissionInterceptor featurePermissionInterceptor,
                                      DataScopeHandlerInterceptor dataScopeHandlerInterceptor) {
        this.featurePermissionInterceptor = featurePermissionInterceptor;
        this.dataScopeHandlerInterceptor = dataScopeHandlerInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(featurePermissionInterceptor)
            .addPathPatterns("/api/**")
            .excludePathPatterns("/api/auth/**");
        registry.addInterceptor(dataScopeHandlerInterceptor)
            .addPathPatterns("/api/**")
            .excludePathPatterns("/api/auth/**");
    }
}