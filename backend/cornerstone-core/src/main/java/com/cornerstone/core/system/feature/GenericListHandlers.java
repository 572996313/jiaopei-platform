package com.cornerstone.core.system.feature;

import java.util.List;

/**
 * 通用列表查询两个控制器的稳定 handlerKey。
 *
 * <p>用字符串常量而不是直接引用控制器类，避免服务层反向依赖 controller 包；
 * 与 {@link FeatureEndpointCatalog#handlerKey} 的生成规则保持一致：
 * 控制器全限定类名 + #方法名(参数全限定名,...)。单测会按真实反射方法校验一次。</p>
 */
public final class GenericListHandlers {

    public static final String PAGE_HANDLER_KEY =
        "com.cornerstone.core.system.controller.GenericListController#page("
            + "java.lang.String,com.cornerstone.core.system.dto.GenericListPageQuery)";

    public static final String LIST_HANDLER_KEY =
        "com.cornerstone.core.system.controller.GenericListController#list("
            + "java.lang.String,com.cornerstone.core.system.dto.GenericListConditionQuery)";

    /** 绑定一个列表资源时同时写入 /page 与 /list 两条接口绑定。 */
    public static final List<String> ALL = List.of(PAGE_HANDLER_KEY, LIST_HANDLER_KEY);

    private GenericListHandlers() {
    }
}
