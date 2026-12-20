package com.cornerstone.core.system.feature;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.common.status.CommonStatus;
import com.cornerstone.core.system.domain.SystemFeatureEntity;
import com.cornerstone.core.system.domain.SystemRoleFeatureEntity;
import com.cornerstone.core.system.mapper.SystemFeatureMapper;
import com.cornerstone.core.system.mapper.SystemRoleFeatureMapper;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** 功能授权的读取与保存，登录快照与角色授权共用同一口径。 */
@Component
public class FeatureGrantService {

    private final SystemFeatureMapper featureMapper;
    private final SystemRoleFeatureMapper roleFeatureMapper;

    public FeatureGrantService(SystemFeatureMapper featureMapper,
                               SystemRoleFeatureMapper roleFeatureMapper) {
        this.featureMapper = featureMapper;
        this.roleFeatureMapper = roleFeatureMapper;
    }

    /**
     * 角色组合下的启用功能与旧权限码派生值。
     * 停用功能仍保留在角色授权里（便于重新启用），但不进入权限快照。
     */
    public RoleFeatureSnapshot loadForRoles(List<Long> roleIds) {
        if (roleIds == null || roleIds.isEmpty()) {
            return new RoleFeatureSnapshot(Set.of(), Set.of(), Set.of());
        }
        Set<Long> grantedFeatureIds = roleFeatureMapper.selectList(
                new LambdaQueryWrapper<SystemRoleFeatureEntity>()
                    .in(SystemRoleFeatureEntity::getRoleId, roleIds))
            .stream()
            .map(SystemRoleFeatureEntity::getFeatureId)
            .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
        if (grantedFeatureIds.isEmpty()) {
            return new RoleFeatureSnapshot(Set.of(), Set.of(), Set.of());
        }
        List<SystemFeatureEntity> features = featureMapper.selectBatchIds(grantedFeatureIds).stream()
            .filter(feature -> CommonStatus.ACTIVE.equalsIgnoreCase(feature.getStatus()))
            .toList();
        Set<Long> activeIds = new LinkedHashSet<>();
        Set<String> legacyCodes = new LinkedHashSet<>();
        Set<String> featureKeys = new LinkedHashSet<>();
        for (SystemFeatureEntity feature : features) {
            activeIds.add(feature.getId());
            if (feature.getFeatureKey() != null && !feature.getFeatureKey().isBlank()) {
                featureKeys.add(feature.getFeatureKey());
            }
            if (feature.getLegacyPermissionCode() != null
                && !feature.getLegacyPermissionCode().isBlank()) {
                legacyCodes.add(feature.getLegacyPermissionCode());
            }
        }
        return new RoleFeatureSnapshot(activeIds, legacyCodes, featureKeys);
    }

    /** 角色授权弹窗回显：包含停用功能，避免保存时静默丢弃。 */
    public List<Long> roleFeatureIds(Long roleId) {
        return roleFeatureMapper.selectList(new LambdaQueryWrapper<SystemRoleFeatureEntity>()
                .eq(SystemRoleFeatureEntity::getRoleId, roleId))
            .stream()
            .map(SystemRoleFeatureEntity::getFeatureId)
            .distinct()
            .toList();
    }

    /** 所有功能占用的旧权限码（含停用功能），用于判断角色 CSV 里哪些码还没有迁移。 */
    public Set<String> allLegacyCodes() {
        return featureMapper.selectList(new LambdaQueryWrapper<SystemFeatureEntity>()
                .isNotNull(SystemFeatureEntity::getLegacyPermissionCode))
            .stream()
            .map(SystemFeatureEntity::getLegacyPermissionCode)
            .filter(code -> code != null && !code.isBlank())
            .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
    }

    public List<Long> roleIdsHoldingFeature(Long featureId) {
        return roleFeatureMapper.selectList(new LambdaQueryWrapper<SystemRoleFeatureEntity>()
                .eq(SystemRoleFeatureEntity::getFeatureId, featureId))
            .stream()
            .map(SystemRoleFeatureEntity::getRoleId)
            .distinct()
            .toList();
    }

    /** 功能ID → 所属页面ID；角色授权保存时校验功能必须挂在已勾选页面下。 */
    public Map<Long, Long> pageIdByFeatureId(Set<Long> featureIds) {
        if (featureIds == null || featureIds.isEmpty()) {
            return Map.of();
        }
        return featureMapper.selectBatchIds(featureIds).stream()
            .collect(Collectors.toMap(SystemFeatureEntity::getId, SystemFeatureEntity::getPageMenuId,
                (left, right) -> left));
    }

    /** 保存角色功能授权：先物理清空再插入，事务由调用方控制。 */
    public void replaceRoleFeatures(Long roleId, Set<Long> featureIds) {
        roleFeatureMapper.physicalDeleteByRoleId(roleId);
        for (Long featureId : featureIds) {
            SystemRoleFeatureEntity relation = new SystemRoleFeatureEntity();
            relation.setRoleId(roleId);
            relation.setFeatureId(featureId);
            relation.setDeleted(Boolean.FALSE);
            roleFeatureMapper.insert(relation);
        }
    }

    public record RoleFeatureSnapshot(Set<Long> featureIds, Set<String> legacyPermissionCodes,
                                      Set<String> featureKeys) {
        public RoleFeatureSnapshot {
            featureIds = featureIds == null ? Set.of() : Set.copyOf(featureIds);
            legacyPermissionCodes = legacyPermissionCodes == null
                ? Set.of() : Set.copyOf(legacyPermissionCodes);
            featureKeys = featureKeys == null ? Set.of() : Set.copyOf(featureKeys);
        }

        public RoleFeatureSnapshot(Set<Long> featureIds, Set<String> legacyPermissionCodes) {
            this(featureIds, legacyPermissionCodes, Set.of());
        }
    }
}