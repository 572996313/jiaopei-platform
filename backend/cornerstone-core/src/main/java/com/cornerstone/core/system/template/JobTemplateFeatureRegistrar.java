package com.cornerstone.core.system.template;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.auth.domain.RoleEntity;
import com.cornerstone.core.auth.controller.SystemRoleController;
import com.cornerstone.core.auth.mapper.RoleMapper;
import com.cornerstone.core.system.controller.SystemFeatureController;
import com.cornerstone.core.common.status.CommonStatus;
import com.cornerstone.core.system.domain.SystemFeatureApiEntity;
import com.cornerstone.core.system.domain.SystemFeatureEntity;
import com.cornerstone.core.system.domain.SystemMenuEntity;
import com.cornerstone.core.system.domain.SystemRoleFeatureEntity;
import com.cornerstone.core.system.feature.FeatureEndpointCatalog;
import com.cornerstone.core.system.feature.FeatureEndpointDescriptor;
import com.cornerstone.core.system.feature.FeaturePermissionCache;
import com.cornerstone.core.system.mapper.SystemFeatureApiMapper;
import com.cornerstone.core.system.mapper.SystemFeatureMapper;
import com.cornerstone.core.system.mapper.SystemMenuMapper;
import com.cornerstone.core.system.mapper.SystemRoleFeatureMapper;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 启动引导：确保「岗位模板」页面功能存在并补齐接口绑定。
 *
 * <p>存量库的 {@code sys_feature} 早已初始化，{@code FeatureBootstrap} 不会再次执行，
 * 所以新增的内置功能与接口绑定要在这里幂等补齐：</p>
 * <ul>
 *   <li>在「岗位模板」页面下确保内置功能 {@code job-template-manage}；</li>
 *   <li>绑定岗位模板维护控制器的全部接口到该功能；</li>
 *   <li>把页面功能清单接口（角色授权弹窗与模板编辑器共用）同时绑定到
 *       {@code job-template-manage} 与 {@code role-assign-menus}，让业务员只拿到角色授权功能也能加载页面列表；</li>
 *   <li>岗位模板列表/详情接口同时绑定到 {@code role-assign-menus}，供角色管理里「套用岗位模板」使用；</li>
 *   <li>角色「套用岗位模板」接口绑定到所有旧权限码为 {@code system:role:manage} 的功能；</li>
 *   <li>平台管理员默认获得该内置功能。</li>
 * </ul>
 */
@Slf4j
@Component
@Order(150)
public class JobTemplateFeatureRegistrar implements ApplicationRunner {

    private static final String MENU_CODE = "system_job_templates";
    private static final String FEATURE_KEY = "job-template-manage";
    private static final String ROLE_ASSIGN_FEATURE_KEY = "role-assign-menus";
    private static final String ROLE_MANAGE_CODE = "system:role:manage";
    private static final String PLATFORM_ADMIN = "PLATFORM_ADMIN";

    private final SystemMenuMapper menuMapper;
    private final SystemFeatureMapper featureMapper;
    private final SystemFeatureApiMapper featureApiMapper;
    private final SystemRoleFeatureMapper roleFeatureMapper;
    private final RoleMapper roleMapper;
    private final FeatureEndpointCatalog endpointCatalog;
    private final FeaturePermissionCache permissionCache;
    private final TransactionTemplate transactionTemplate;

    public JobTemplateFeatureRegistrar(SystemMenuMapper menuMapper,
                                       SystemFeatureMapper featureMapper,
                                       SystemFeatureApiMapper featureApiMapper,
                                       SystemRoleFeatureMapper roleFeatureMapper,
                                       RoleMapper roleMapper,
                                       FeatureEndpointCatalog endpointCatalog,
                                       FeaturePermissionCache permissionCache,
                                       TransactionTemplate transactionTemplate) {
        this.menuMapper = menuMapper;
        this.featureMapper = featureMapper;
        this.featureApiMapper = featureApiMapper;
        this.roleFeatureMapper = roleFeatureMapper;
        this.roleMapper = roleMapper;
        this.endpointCatalog = endpointCatalog;
        this.permissionCache = permissionCache;
        this.transactionTemplate = transactionTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        SystemMenuEntity page = menuMapper.selectOne(new LambdaQueryWrapper<SystemMenuEntity>()
            .eq(SystemMenuEntity::getMenuCode, MENU_CODE));
        if (page == null) {
            log.warn("岗位模板引导：找不到页面菜单 {}，跳过功能与接口绑定", MENU_CODE);
            return;
        }
        Integer bound = transactionTemplate.execute(status -> register(page));
        permissionCache.refresh();
        if (bound != null && bound > 0) {
            log.info("岗位模板功能引导完成：新增接口绑定 {} 条", bound);
        }
    }

    private int register(SystemMenuEntity page) {
        SystemFeatureEntity jobTemplateFeature = ensureFeature(page);
        SystemFeatureEntity roleAssignFeature = featureMapper.selectOne(
            new LambdaQueryWrapper<SystemFeatureEntity>()
                .eq(SystemFeatureEntity::getFeatureKey, ROLE_ASSIGN_FEATURE_KEY));
        ensurePlatformAdminGrant(jobTemplateFeature.getId());

        int inserted = 0;
        List<FeatureEndpointDescriptor> descriptors = endpointCatalog.list();
        String jobTemplateController = "com.cornerstone.core.system.controller.JobTemplateController";
        String featureController = SystemFeatureController.class.getName();
        String roleController = SystemRoleController.class.getName();
        for (FeatureEndpointDescriptor descriptor : descriptors) {
            String key = descriptor.handlerKey();
            if (jobTemplateController.equals(descriptor.controllerClass())) {
                inserted += bind(jobTemplateFeature.getId(), key);
                if (roleAssignFeature != null && isReadEndpoint(descriptor)) {
                    inserted += bind(roleAssignFeature.getId(), key);
                }
                continue;
            }
            if (featureController.equals(descriptor.controllerClass()) && key.contains("#pages(")) {
                inserted += bind(jobTemplateFeature.getId(), key);
                if (roleAssignFeature != null) {
                    inserted += bind(roleAssignFeature.getId(), key);
                }
                continue;
            }
            if (roleController.equals(descriptor.controllerClass()) && key.contains("#applyTemplate(")) {
                for (SystemFeatureEntity feature : featuresWithRoleManageCode()) {
                    inserted += bind(feature.getId(), key);
                }
            }
        }
        return inserted;
    }

    private SystemFeatureEntity ensureFeature(SystemMenuEntity page) {
        SystemFeatureEntity existing = featureMapper.selectOne(new LambdaQueryWrapper<SystemFeatureEntity>()
            .eq(SystemFeatureEntity::getFeatureKey, FEATURE_KEY));
        if (existing != null) {
            return existing;
        }
        SystemFeatureEntity feature = new SystemFeatureEntity();
        feature.setPageMenuId(page.getId());
        feature.setFeatureKey(FEATURE_KEY);
        feature.setFeatureName("维护岗位模板");
        feature.setDescription("新增、编辑、删除岗位模板并配置页面、功能与数据范围（内置功能，不允许删除）");
        feature.setSensitiveFlag(Boolean.FALSE);
        feature.setBuiltIn(Boolean.TRUE);
        feature.setSortNo(10);
        feature.setStatus(CommonStatus.ACTIVE);
        feature.setDeleted(Boolean.FALSE);
        featureMapper.insert(feature);
        return feature;
    }

    private void ensurePlatformAdminGrant(Long featureId) {
        RoleEntity platformAdmin = roleMapper.selectOne(new LambdaQueryWrapper<RoleEntity>()
            .eq(RoleEntity::getRoleCode, PLATFORM_ADMIN));
        if (platformAdmin == null) {
            return;
        }
        Long count = roleFeatureMapper.selectCount(new LambdaQueryWrapper<SystemRoleFeatureEntity>()
            .eq(SystemRoleFeatureEntity::getRoleId, platformAdmin.getId())
            .eq(SystemRoleFeatureEntity::getFeatureId, featureId));
        if (count != null && count > 0) {
            return;
        }
        SystemRoleFeatureEntity relation = new SystemRoleFeatureEntity();
        relation.setRoleId(platformAdmin.getId());
        relation.setFeatureId(featureId);
        relation.setDeleted(Boolean.FALSE);
        roleFeatureMapper.insert(relation);
    }

    private List<SystemFeatureEntity> featuresWithRoleManageCode() {
        List<SystemFeatureEntity> result = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        List<SystemFeatureEntity> features = featureMapper.selectList(
            new LambdaQueryWrapper<SystemFeatureEntity>()
                .eq(SystemFeatureEntity::getLegacyPermissionCode, ROLE_MANAGE_CODE));
        for (SystemFeatureEntity feature : features) {
            if (feature.getId() != null && seen.add(String.valueOf(feature.getId()))) {
                result.add(feature);
            }
        }
        return result;
    }

    private int bind(Long featureId, String handlerKey) {
        Long count = featureApiMapper.selectCount(new LambdaQueryWrapper<SystemFeatureApiEntity>()
            .eq(SystemFeatureApiEntity::getFeatureId, featureId)
            .eq(SystemFeatureApiEntity::getHandlerKey, handlerKey));
        if (count != null && count > 0) {
            return 0;
        }
        SystemFeatureApiEntity api = new SystemFeatureApiEntity();
        api.setFeatureId(featureId);
        api.setHandlerKey(handlerKey);
        api.setDeleted(Boolean.FALSE);
        featureApiMapper.insert(api);
        return 1;
    }

    private boolean isReadEndpoint(FeatureEndpointDescriptor descriptor) {
        return !descriptor.write();
    }
}
