package com.cornerstone.core.system.feature;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.system.domain.SystemFeatureEntity;
import com.cornerstone.core.system.domain.SystemJobTemplateItemEntity;
import com.cornerstone.core.system.domain.SystemMenuEntity;
import com.cornerstone.core.system.mapper.SystemFeatureMapper;
import com.cornerstone.core.system.mapper.SystemJobTemplateItemMapper;
import com.cornerstone.core.system.mapper.SystemMenuMapper;
import com.cornerstone.core.system.mapper.SystemRoleMenuMapper;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 一次性清理：删除菜单里的按钮（button）节点。
 *
 * <p>2026-12 起按钮只在列表配置（{@code sys_list_config.actions_json}）里定义，授权粒度由
 * 页面功能（{@code sys_feature}）承载，菜单节点只保留目录（catalog）与页面（menu）。</p>
 *
 * <p><b>为什么用启动任务而不是迁移脚本</b>：全新库的 Flyway 迁移里仍保留着历史的按钮种子，
 * 而 {@link FeatureBootstrap}（{@code @Order(100)}）播种时要按按钮节点的 menu_code 把
 * 「组织架构维护」等接口声明键挂回父页面。迁移在应用启动前执行，若在迁移里直接删按钮，
 * 全新安装会"先删后播种"，非平台角色会丢掉写权限。因此清理排在
 * {@code FeatureBootstrap} 之后（{@code @Order(300)}），并在功能表为空时主动放弃，
 * 绝不把播种来源提前清掉。</p>
 */
@Slf4j
@Component
@Order(300)
public class LegacyMenuButtonCleanup implements ApplicationRunner {

    private static final String TYPE_BUTTON = "button";

    private final SystemMenuMapper menuMapper;
    private final SystemRoleMenuMapper roleMenuMapper;
    private final SystemJobTemplateItemMapper jobTemplateItemMapper;
    private final SystemFeatureMapper featureMapper;
    private final TransactionTemplate transactionTemplate;

    public LegacyMenuButtonCleanup(SystemMenuMapper menuMapper,
                                   SystemRoleMenuMapper roleMenuMapper,
                                   SystemJobTemplateItemMapper jobTemplateItemMapper,
                                   SystemFeatureMapper featureMapper,
                                   TransactionTemplate transactionTemplate) {
        this.menuMapper = menuMapper;
        this.roleMenuMapper = roleMenuMapper;
        this.jobTemplateItemMapper = jobTemplateItemMapper;
        this.featureMapper = featureMapper;
        this.transactionTemplate = transactionTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<SystemMenuEntity> buttons = menuMapper.selectList(new LambdaQueryWrapper<SystemMenuEntity>()
            .eq(SystemMenuEntity::getMenuType, TYPE_BUTTON));
        if (buttons.isEmpty()) {
            return;
        }
        // 安全闸：功能表为空说明还没播种，此时删按钮等于删掉播种来源（见类注释）
        Long featureCount = featureMapper.selectCount(new LambdaQueryWrapper<SystemFeatureEntity>());
        if (featureCount == null || featureCount == 0) {
            log.warn("菜单按钮清理跳过：页面功能尚未播种，保留按钮节点 {} 个供下次启动迁移", buttons.size());
            return;
        }
        Integer removed = transactionTemplate.execute(status -> {
            for (SystemMenuEntity button : buttons) {
                // 先删授权关系与模板引用，再删节点：sys_role_menu 对 sys_menu 有外键
                roleMenuMapper.physicalDeleteByMenuId(button.getId());
                jobTemplateItemMapper.delete(new LambdaQueryWrapper<SystemJobTemplateItemEntity>()
                    .eq(SystemJobTemplateItemEntity::getItemType, SystemJobTemplateItemEntity.TYPE_MENU)
                    .eq(SystemJobTemplateItemEntity::getItemId, button.getId()));
                menuMapper.physicalDeleteById(button.getId());
            }
            return buttons.size();
        });
        log.info("菜单按钮节点清理完成：删除 {} 个 button 节点及其授权关系（按钮改由列表配置维护）", removed);
    }
}
