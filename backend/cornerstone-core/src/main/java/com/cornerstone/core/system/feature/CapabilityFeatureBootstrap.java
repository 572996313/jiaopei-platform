package com.cornerstone.core.system.feature;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.system.domain.SystemFeatureApiEntity;
import com.cornerstone.core.system.domain.SystemFeatureEntity;
import com.cornerstone.core.system.domain.SystemMenuEntity;
import com.cornerstone.core.system.mapper.SystemFeatureApiMapper;
import com.cornerstone.core.system.mapper.SystemFeatureMapper;
import com.cornerstone.core.system.mapper.SystemMenuMapper;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 跨页面能力兜底：保证 {@code miniapp-access}/{@code file-upload} 两条功能行
 * 存在且挂在「系统能力」隐藏页下。
 *
 * <p>全新库由 {@link FeatureBootstrap}（{@code @Order(100)}）按稳定键直接播种；
 * 本任务排在它之后，只做兜底：某条能力功能缺失（如旧版本升级、被误删）时按稳定键
 * 补种，已存在但页面归属不对的行换挂到能力页。键名正确即视为就位，幂等空转。</p>
 */
@Slf4j
@Component
@Order(110)
public class CapabilityFeatureBootstrap implements ApplicationRunner {

    private static final String CAPABILITY_PAGE_CODE = "system_capabilities";
    private static final String TYPE_MENU = "menu";

    /** 稳定功能键 → 中文名；与 FeatureBootstrap.CAPABILITY_FEATURES 保持一致 */
    private static final Map<String, String> CAPABILITIES = new LinkedHashMap<>();

    static {
        CAPABILITIES.put("miniapp-access", "小程序端访问");
        CAPABILITIES.put("file-upload", "文件上传");
        CAPABILITIES.put("sensitive-reveal", "敏感字段查看明文");
    }

    private final SystemFeatureMapper featureMapper;
    private final SystemMenuMapper menuMapper;
    private final SystemFeatureApiMapper featureApiMapper;
    private final FeatureEndpointCatalog endpointCatalog;
    private final FeaturePermissionCache permissionCache;
    private final TransactionTemplate transactionTemplate;

    public CapabilityFeatureBootstrap(SystemFeatureMapper featureMapper,
                                      SystemMenuMapper menuMapper,
                                      SystemFeatureApiMapper featureApiMapper,
                                      FeatureEndpointCatalog endpointCatalog,
                                      FeaturePermissionCache permissionCache,
                                      TransactionTemplate transactionTemplate) {
        this.featureMapper = featureMapper;
        this.menuMapper = menuMapper;
        this.featureApiMapper = featureApiMapper;
        this.endpointCatalog = endpointCatalog;
        this.permissionCache = permissionCache;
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
            log.warn("系统能力页未找到（{}），跳过跨页面能力兜底", CAPABILITY_PAGE_CODE);
            return;
        }
        Integer changed = transactionTemplate.execute(status -> {
            int count = migrate(page);
            count += bindCapabilityEndpoints();
            return count;
        });
        if (changed != null && changed > 0) {
            // 能力功能可能是本次启动刚补种的：必须同周期刷新绑定缓存并补绑接口，否则要等第二次重启才生效
            permissionCache.refresh();
            log.info("跨页面能力兜底完成：{} 条功能/绑定已补种、换页或补绑", changed);
        }
    }

    /**
     * 能力功能补种后为 {@code @FeatureApi} 声明的接口补绑（含已被管理员软删的绑定不复活）。
     * 与 FeatureBootstrap.bindDeclaredEndpoints 同口径，但专门兜底「功能刚创建、上一引导器已跑完」的时序差。
     */
    private int bindCapabilityEndpoints() {
        Map<String, Long> featureIdByKey = new java.util.HashMap<>();
        for (String key : CAPABILITIES.keySet()) {
            featureMapper.selectList(new LambdaQueryWrapper<SystemFeatureEntity>()
                    .eq(SystemFeatureEntity::getFeatureKey, key))
                .stream()
                .findFirst()
                .ifPresent(feature -> featureIdByKey.put(key, feature.getId()));
        }
        if (featureIdByKey.isEmpty()) {
            return 0;
        }
        java.util.Set<String> everBound = new java.util.HashSet<>();
        for (String key : featureIdByKey.keySet()) {
            Long featureId = featureIdByKey.get(key);
            // 含软删行：出现过即视为曾经绑定过，避免管理员解绑后被启动任务复活
            featureApiMapper.selectList(new LambdaQueryWrapper<SystemFeatureApiEntity>()
                    .eq(SystemFeatureApiEntity::getFeatureId, featureId))
                .forEach(api -> everBound.add(featureId + "|" + api.getHandlerKey()
                    + "|" + (api.getResourceCode() == null ? "" : api.getResourceCode().trim())));
        }
        int count = 0;
        for (FeatureEndpointDescriptor descriptor : endpointCatalog.list()) {
            for (String key : descriptor.featureKeys()) {
                Long featureId = featureIdByKey.get(key);
                if (featureId == null) {
                    continue;
                }
                String identity = featureId + "|" + descriptor.handlerKey() + "|";
                if (!everBound.add(identity)) {
                    continue;
                }
                SystemFeatureApiEntity api = new SystemFeatureApiEntity();
                api.setFeatureId(featureId);
                api.setHandlerKey(descriptor.handlerKey());
                api.setResourceCode("");
                api.setDeleted(Boolean.FALSE);
                featureApiMapper.insert(api);
                count++;
            }
        }
        return count;
    }

    private int migrate(SystemMenuEntity page) {
        int changed = 0;
        for (Map.Entry<String, String> entry : CAPABILITIES.entrySet()) {
            String featureKey = entry.getKey();
            SystemFeatureEntity feature = featureMapper.selectList(
                    new LambdaQueryWrapper<SystemFeatureEntity>()
                        .eq(SystemFeatureEntity::getFeatureKey, featureKey))
                .stream()
                .findFirst()
                .orElse(null);
            if (feature == null) {
                // 兜底补种：缺失（或被物理删除）时按稳定键重建，角色授权需重新勾选
                SystemFeatureEntity created = new SystemFeatureEntity();
                created.setPageMenuId(page.getId());
                created.setFeatureKey(featureKey);
                created.setFeatureName(entry.getValue());
                created.setDescription("跨页面能力（不属于任何业务页面，由系统能力页统一授权）");
                created.setSensitiveFlag(Boolean.FALSE);
                created.setBuiltIn(Boolean.TRUE);
                created.setSortNo(10);
                created.setStatus("active");
                created.setDeleted(Boolean.FALSE);
                featureMapper.insert(created);
                changed++;
                continue;
            }
            if (!page.getId().equals(feature.getPageMenuId())) {
                feature.setPageMenuId(page.getId());
                featureMapper.updateById(feature);
                changed++;
            }
        }
        return changed;
    }
}
