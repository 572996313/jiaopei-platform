package com.cornerstone.core.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.api.PageResult;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.model.QueryDefinition;
import com.cornerstone.core.common.status.CommonStatus;
import com.cornerstone.core.system.domain.entity.SystemConfigEntity;
import com.cornerstone.core.system.dto.SystemConfigCreateRequest;
import com.cornerstone.core.system.dto.SystemConfigPageQuery;
import com.cornerstone.core.system.dto.SystemConfigUpdateRequest;
import com.cornerstone.core.system.dto.SystemConfigView;
import com.cornerstone.core.system.mapper.SystemConfigMapper;
import com.cornerstone.core.system.service.SystemConfigService;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.List;

@Service
public class SystemConfigServiceImpl implements SystemConfigService {

    /**
     * 系统参数列表：可查/可排字段由实体注解推导；未指定排序时沿用
     * 「排序号升序、配置键升序」，用稳定列而不是主键承接第二排序键。
     */
    private static final QueryDefinition<SystemConfigEntity> QUERY =
        QueryDefinition.of(SystemConfigEntity.class)
            .defaultSort("sortOrder", true)
            .stableSort("configKey");

    private final SystemConfigMapper systemConfigMapper;

    public SystemConfigServiceImpl(SystemConfigMapper systemConfigMapper) {
        this.systemConfigMapper = systemConfigMapper;
    }

    @Override
    public List<SystemConfigView> listConfigs() {
        return systemConfigMapper.selectList(null).stream()
            .map(this::toView)
            .toList();
    }

    @Override
    public PageResult<SystemConfigView> pageConfigs(SystemConfigPageQuery query) {
        QueryWrapper<SystemConfigEntity> wrapper = QUERY.newWrapper();
        // 关键字候选字段由实体 keyword=true 声明，列表配置只能在其中收窄
        QUERY.applyKeyword(wrapper, query.getKeyword(), query.getKeywordFields());
        String configGroup = query.getConfigGroup();
        if (configGroup != null && !configGroup.isBlank()) {
            wrapper.eq(QUERY.column("configGroup"), configGroup.trim());
        }
        String status = query.getStatus();
        if (status != null && !status.isBlank()) {
            wrapper.eq(QUERY.column("status"), status.trim());
        }
        QUERY.apply(wrapper, query);

        Page<SystemConfigEntity> page = systemConfigMapper.selectPage(
            query.toPage(), wrapper);
        return PageResult.of(page, this::toView);
    }

    @Override
    public SystemConfigView getConfig(Long id) {
        SystemConfigEntity entity = systemConfigMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "配置项不存在");
        }
        return toView(entity);
    }

    @Override
    @Cacheable(value = "systemConfig", key = "#key", unless = "#result == null")
    public String getConfigValue(String key, String defaultValue) {
        LambdaQueryWrapper<SystemConfigEntity> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(SystemConfigEntity::getConfigKey, key)
               .eq(SystemConfigEntity::getStatus, CommonStatus.ACTIVE);
        SystemConfigEntity entity = systemConfigMapper.selectOne(wrapper);
        return entity != null ? entity.getConfigValue() : defaultValue;
    }

    @Override
    public Boolean getBooleanConfig(String key, Boolean defaultValue) {
        String value = getConfigValue(key, null);
        if (value == null) {
            return defaultValue;
        }
        return "true".equalsIgnoreCase(value) || "1".equals(value);
    }

    @Override
    public Integer getIntConfig(String key, Integer defaultValue) {
        String value = getConfigValue(key, null);
        if (value == null) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    @Override
    @Transactional
    @CacheEvict(value = "systemConfig", key = "#result.configKey()")
    public SystemConfigView createConfig(SystemConfigCreateRequest request) {
        LambdaQueryWrapper<SystemConfigEntity> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(SystemConfigEntity::getConfigKey, request.configKey());
        if (systemConfigMapper.selectCount(wrapper) > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "配置键已存在");
        }

        SystemConfigEntity entity = new SystemConfigEntity();
        entity.setConfigKey(request.configKey());
        entity.setConfigValue(request.configValue());
        entity.setValueType(request.valueType());
        entity.setConfigGroup(request.configGroup());
        entity.setDisplayName(request.displayName());
        entity.setDescription(request.description());
        entity.setDefaultValue(request.defaultValue());
        entity.setIsSystem(request.isSystem());
        entity.setSortOrder(request.sortOrder());
        entity.setStatus(CommonStatus.requireValidOrDefault("配置状态", request.status()));

        systemConfigMapper.insert(entity);
        return toView(entity);
    }

    @Override
    @Transactional
    @CacheEvict(value = "systemConfig", allEntries = true)
    public SystemConfigView updateConfig(Long id, SystemConfigUpdateRequest request) {
        SystemConfigEntity entity = systemConfigMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "配置项不存在");
        }

        entity.setConfigValue(request.configValue());
        entity.setDisplayName(request.displayName());
        entity.setDescription(request.description());
        entity.setSortOrder(request.sortOrder());
        entity.setStatus(CommonStatus.requireValidIfPresent("配置状态", request.status()));

        systemConfigMapper.updateById(entity);
        return toView(entity);
    }

    @Override
    @Transactional
    @CacheEvict(value = "systemConfig", allEntries = true)
    public void deleteConfig(Long id) {
        deleteOne(id);
    }

    @Override
    @Transactional
    @CacheEvict(value = "systemConfig", allEntries = true)
    public void deleteBatch(List<Long> ids) {
        // 去重后逐条复用单删守卫；任一条失败抛异常，整批回滚
        for (Long id : new LinkedHashSet<>(ids)) {
            deleteOne(id);
        }
    }

    private void deleteOne(Long id) {
        SystemConfigEntity entity = systemConfigMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "配置项不存在");
        }
        if (Boolean.TRUE.equals(entity.getIsSystem())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "系统内置配置不允许删除");
        }

        systemConfigMapper.physicalDeleteById(id);
    }

    private SystemConfigView toView(SystemConfigEntity entity) {
        return new SystemConfigView(
            entity.getId(),
            entity.getConfigKey(),
            entity.getConfigValue(),
            entity.getValueType(),
            entity.getConfigGroup(),
            entity.getDisplayName(),
            entity.getDescription(),
            entity.getDefaultValue(),
            entity.getIsSystem(),
            entity.getSortOrder(),
            entity.getStatus()
        );
    }
}
