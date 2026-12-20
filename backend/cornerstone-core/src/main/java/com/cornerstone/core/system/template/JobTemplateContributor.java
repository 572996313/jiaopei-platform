package com.cornerstone.core.system.template;

import java.util.List;

/**
 * 内置岗位模板的贡献接口（底座 SPI）。
 *
 * <p>各业务模块在代码里声明本行业的典型岗位模板（页面菜单编码 + 页面功能业务键 + 数据范围档位），
 * 启动时由 {@link JobTemplateBootstrap} 按模板编码幂等写入 {@code sys_job_template} 系列表。
 * 底座本身不感知任何行业岗位，也不把业务模板写进迁移脚本（新库启动时 {@code sys_feature}
 * 还没生成，迁移里无法按功能业务键建立关联）。</p>
 *
 * <p>已存在的模板不会覆盖：管理员在界面上调整过内置模板后，重启不会把配置改回去。</p>
 */
public interface JobTemplateContributor {

    /** 本模块贡献的内置岗位模板；可为空列表。 */
    List<JobTemplateSeed> templates();

    /**
     * 一条内置岗位模板。
     *
     * @param code        模板编码（全局唯一，幂等键）
     * @param name        模板名称（岗位名称）
     * @param description 模板说明
     * @param sortNo      排序号
     * @param menuCodes   模板包含的页面菜单编码（{@code sys_menu.menu_code}）
     * @param featureKeys 模板包含的页面功能业务键（{@code sys_feature.feature_key}）
     * @param scopes      模板包含的数据范围档位
     */
    record JobTemplateSeed(
        String code,
        String name,
        String description,
        Integer sortNo,
        List<String> menuCodes,
        List<String> featureKeys,
        List<JobTemplateScopeSeed> scopes
    ) {
    }

    /**
     * 内置模板的一项数据范围档位。
     *
     * @param dimensionKey 数据范围维度标识
     * @param scopeLevel   数据范围档位码（只允许不需要选择节点的档位）
     */
    record JobTemplateScopeSeed(String dimensionKey, String scopeLevel) {
    }
}
