package com.cornerstone.core.system.feature;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.system.domain.SystemFeatureEntity;
import com.cornerstone.core.system.domain.SystemMenuEntity;
import com.cornerstone.core.system.mapper.SystemFeatureMapper;
import com.cornerstone.core.system.mapper.SystemMenuMapper;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 把跨页面能力从「页面功能」兜底页迁到「系统能力」隐藏页。
 *
 * <p>小程序端访问、文件上传不属于任何业务页面，播种时挂在了「页面功能」页下。
 * V186/V216 只建了 {@code system_capabilities} 页面节点；功能行必须等
 * {@link FeatureBootstrap}（{@code @Order(100)}）播种之后再迁，因为全新库里
 * 迁移早于功能创建，迁移里 UPDATE 会落空。本任务排在播种后、列表按钮迁移前，
 * 按 {@code legacy_permission_code} 匹配（旧功能键是随机生成的，不能按 key 找），
 * 只改功能行的页面归属与键名，不动 ID，角色授权与接口绑定自然保留。</p>
 *
 * <p>幂等：已经在目标页且键名正确的功能行直接跳过。</p>
 */
@Slf4j
@Component
@Order(110)
public class CapabilityFeatureBootstrap implements ApplicationRunner {

    private static final String CAPABILITY_PAGE_CODE = "system_capabilities";
    private static final String TYPE_MENU = "menu";

    /** 旧权限码 → 稳定功能键 / 中文名；后续前端直接按这些键判显隐 */
    private static final Map<String, String[]> CAPABILITIES = new LinkedHashMap<>();

    static {
        CAPABILITIES.put("miniapp:access", new String[] {"miniapp-access", "小程序端访问"});
        CAPABILITIES.put("system:file:upload", new String[] {"file-upload", "文件上传"});
    }

    private final SystemFeatureMapper featureMapper;
    private final SystemMenuMapper menuMapper;
    private final TransactionTemplate transactionTemplate;

    public CapabilityFeatureBootstrap(SystemFeatureMapper featureMapper,
                                      SystemMenuMapper menuMapper,
                                      TransactionTemplate transactionTemplate) {
        this.featureMapper = featureMapper;
        this.menuMapper = menuMapper;
        this.transactionTemplate = transactionTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        SystemMenuEntity page = menuMapper.selectList(new LambdaQueryWrapper<SystemMenuEntity>()
                .eq(SystemMenuEntity::getMenuCode, CAPABILITY_PAGE_CODE)
                .eq(SystemMenuEntity::getMenuType, TYPE_MENU))
            .stream()
            .findFirst()
            .orElse(null);
        if (page == null) {
            log.warn("系统能力页未找到（{}），跳过跨页面能力迁移", CAPABILITY_PAGE_CODE);
            return;
        }
        Integer changed = transactionTemplate.execute(status -> migrate(page));
        if (changed != null && changed > 0) {
            log.info("跨页面能力迁移完成：{} 个功能已挂到「系统能力」页", changed);
        }
    }

    private int migrate(SystemMenuEntity page) {
        int changed = 0;
        for (Map.Entry<String, String[]> entry : CAPABILITIES.entrySet()) {
            List<SystemFeatureEntity> features = featureMapper.selectList(
                    new LambdaQueryWrapper<SystemFeatureEntity>()
                        .eq(SystemFeatureEntity::getLegacyPermissionCode, entry.getKey()))
                .stream()
                .sorted(Comparator.comparing(SystemFeatureEntity::getId))
                .toList();
            if (features.isEmpty()) {
                continue;
            }
            String targetKey = entry.getValue()[0];
            String targetName = entry.getValue()[1];
            boolean renamed = false;
            for (SystemFeatureEntity feature : features) {
                boolean touched = false;
                if (!page.getId().equals(feature.getPageMenuId())) {
                    feature.setPageMenuId(page.getId());
                    touched = true;
                }
                // 同码有多条时只把第一条改成稳定键，其余的换页保留旧键，避免键冲突
                if (!renamed && !targetKey.equals(feature.getFeatureKey())) {
                    if (keyAvailable(targetKey, feature.getId())) {
                        feature.setFeatureKey(targetKey);
                        renamed = true;
                        touched = true;
                    } else {
                        log.warn("功能键 {} 已被占用，功能 {} 保留原键 {}", targetKey,
                            feature.getId(), feature.getFeatureKey());
                        renamed = true;
                    }
                }
                if (targetKey.equals(feature.getFeatureKey())
                    && !targetName.equals(feature.getFeatureName())) {
                    feature.setFeatureName(targetName);
                    touched = true;
                }
                if (touched) {
                    featureMapper.updateById(feature);
                    changed++;
                }
            }
        }
        return changed;
    }

    private boolean keyAvailable(String featureKey, Long selfId) {
        Long count = featureMapper.selectCount(new LambdaQueryWrapper<SystemFeatureEntity>()
            .eq(SystemFeatureEntity::getFeatureKey, featureKey)
            .ne(SystemFeatureEntity::getId, selfId));
        return count == null || count == 0;
    }
}
