package com.cornerstone.core.system.feature;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记「接口由页面功能目录纳管」的控制器。
 *
 * <p>这类控制器的写接口不再声明 {@code @RequiresPermission}：实际准入由
 * {@link FeaturePermissionInterceptor} 按功能绑定判定，未绑定写接口一律拒绝。
 * 标记本身不授予任何权限，只用于架构守护测试区分新旧两条链路。</p>
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface FeatureManaged {
}