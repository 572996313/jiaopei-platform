package com.cornerstone.core.auth.annotation;

import com.cornerstone.core.auth.scope.DataScopeMode;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 声明接口涉及的数据范围资源（通常是表名）。
 *
 * <p>页面只是入口，真正执行 SQL 的是接口；一个接口被多个页面共用时只声明一次。
 * 页面与接口的归属仍以 {@code sys_feature_api.handler_key} 为准，用于权限洞察对账，
 * 不作为放宽范围的依据。</p>
 *
 * <p>默认 {@link DataScopeMode#AUTO}；写接口或语义复杂、需要业务报错提示的接口
 * 显式写 {@link DataScopeMode#EXPLICIT}，由服务层自己收口。</p>
 */
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface DataScope {

    /** 涉及的资源键，与 {@code DataScopeResource.key()} 一致，通常是表名。 */
    String[] resources();

    /** 执行模式；默认 AUTO。 */
    DataScopeMode mode() default DataScopeMode.AUTO;
}
