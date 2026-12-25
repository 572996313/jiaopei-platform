package com.cornerstone.core.system.feature;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记接口归属的页面功能键（接口绑定声明的唯一事实源）。
 *
 * <p>值是 {@code sys_feature.feature_key}：动作目录登记的 actionKey，或页面菜单码风格的键。
 * 启动引导器每次启动按此幂等补绑定 {@code sys_feature_api}；同一端点绑多键时数组任一命中即可授权。
 * 写接口必须声明本注解（架构守护测试强制），读接口不声明则仅需登录。</p>
 */
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
public @interface FeatureApi {

    String[] value();
}
