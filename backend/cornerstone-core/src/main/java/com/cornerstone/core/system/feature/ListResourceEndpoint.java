package com.cornerstone.core.system.feature;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记「通用列表查询」接口：所有列表资源共用同一对控制器方法，
 * 访问权不能只按 handler_key 判定，必须结合路径里的 {@code resourceCode}
 * 命中 {@code sys_feature_api.resource_code} 的绑定。
 *
 * <p>被标记的接口不出现在普通接口选择器里，只能在「页面功能」里按列表资源配置。</p>
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface ListResourceEndpoint {
}
