package com.cornerstone.core.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.auth.context.AuthContext;
import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.auth.domain.RoleDataScopeEntity;
import com.cornerstone.core.auth.domain.RoleEntity;
import com.cornerstone.core.auth.mapper.RoleDataScopeMapper;
import com.cornerstone.core.auth.mapper.RoleMapper;
import com.cornerstone.core.auth.scope.DataScopeLevel;
import com.cornerstone.core.auth.scope.RoleDataScopeDimension;
import com.cornerstone.core.auth.scope.RoleDataScopeLevel;
import com.cornerstone.core.auth.scope.RoleSchemeResolution;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.system.dto.RoleDataScopeUpdate;
import com.cornerstone.core.system.dto.RoleDataScopeView;
import com.cornerstone.core.system.service.RoleDataScopeSchemeService;
import com.cornerstone.core.system.service.RoleDataScopeService;
import com.cornerstone.core.tenant.domain.InstitutionEntity;
import com.cornerstone.core.tenant.mapper.InstitutionMapper;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RoleDataScopeServiceImpl implements RoleDataScopeService {

    /** 非自定义档的占位值：档位以登录用户为锚点，不需要节点 */
    static final long ANCHOR_VALUE = 0L;
    private static final String PLATFORM_ADMIN_ROLE = "PLATFORM_ADMIN";

    private final RoleDataScopeMapper roleDataScopeMapper;
    private final RoleMapper roleMapper;
    private final InstitutionMapper institutionMapper;
    /** 各业务模块注册的维度；模块未装配时列表为空，界面整块隐藏 */
    private final List<RoleDataScopeDimension> dimensions;
    /** 角色挂载的数据范围方案；决定该角色参与哪些维度 */
    private final RoleDataScopeSchemeService schemeService;

    public RoleDataScopeServiceImpl(RoleDataScopeMapper roleDataScopeMapper,
                                    RoleMapper roleMapper,
                                    InstitutionMapper institutionMapper,
                                    List<RoleDataScopeDimension> dimensions,
                                    RoleDataScopeSchemeService schemeService) {
        this.roleDataScopeMapper = roleDataScopeMapper;
        this.roleMapper = roleMapper;
        this.institutionMapper = institutionMapper;
        this.dimensions = dimensions;
        this.schemeService = schemeService;
    }

    @Override
    public List<RoleDataScopeView> list(Long roleId, Long institutionId) {
        return list(roleId, institutionId, null);
    }

    @Override
    public List<RoleDataScopeView> list(Long roleId, Long institutionId, String schemeCode) {
        requireRole(roleId);
        Long resolvedInstitutionId = resolveInstitution(institutionId);
        RoleSchemeResolution scheme = schemeService.describe(schemeCode, roleId);
        List<RoleDataScopeView> result = new ArrayList<>();
        // 界面按维度序号排列（组织 → 部门 → 校区），不依赖 Spring 注入顺序
        List<RoleDataScopeDimension> ordered = dimensions.stream()
            .filter(dimension -> scheme.applies(dimension.dimensionKey()))
            .sorted(java.util.Comparator.comparingInt(RoleDataScopeDimension::order))
            .toList();
        for (RoleDataScopeDimension dimension : ordered) {
            List<RoleDataScopeEntity> rows = rows(roleId, resolvedInstitutionId, dimension.dimensionKey());
            // 同一维度只会有一种档位（保存时整组替换），取首行的档位即可
            String level = rows.isEmpty() ? DataScopeLevel.ALL : rows.get(0).getScopeLevel();
            if (!DataScopeLevel.isValid(level)) {
                level = DataScopeLevel.ALL;
            }
            List<Long> values = DataScopeLevel.requiresValues(level)
                ? rows.stream().map(RoleDataScopeEntity::getScopeValue).filter(value -> value != ANCHOR_VALUE).toList()
                : List.of();
            result.add(new RoleDataScopeView(
                dimension.dimensionKey(),
                dimension.dimensionLabel(),
                dimension.levels(),
                level,
                !rows.isEmpty(),
                values,
                dimension.options(resolvedInstitutionId)
            ));
        }
        return result;
    }

    @Override
    @Transactional
    public void replace(Long roleId, Long institutionId, List<RoleDataScopeUpdate> updates) {
        if (updates == null) {
            return;
        }
        requireRole(roleId);
        Long resolvedInstitutionId = resolveInstitution(institutionId);
        // 只允许保存方案包含的维度：方案外的行运行时永远不会被读取，写进去只会造成误解
        RoleSchemeResolution scheme = schemeService.resolveForRole(roleId);
        Map<String, RoleDataScopeDimension> dimensionByKey = dimensions.stream()
            .collect(Collectors.toMap(RoleDataScopeDimension::dimensionKey, Function.identity(),
                (left, right) -> left, LinkedHashMap::new));
        Set<String> seen = new LinkedHashSet<>();
        for (RoleDataScopeUpdate update : updates) {
            if (!seen.add(update.dimensionKey())) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "数据范围维度重复：" + update.dimensionKey());
            }
            RoleDataScopeDimension dimension = dimensionByKey.get(update.dimensionKey());
            if (dimension == null) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "未知的数据范围维度：" + update.dimensionKey());
            }
            if (!scheme.applies(dimension.dimensionKey())) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "当前数据范围方案「" + scheme.schemeLabel() + "」不包含维度："
                        + dimension.dimensionLabel());
            }
            String level = update.scopeLevel();
            if (!DataScopeLevel.isValid(level)) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "数据范围档位只能是 ALL、ORG_AND_BELOW、DEPT、DEPT_AND_BELOW、SELF、RELATED 或 CUSTOM");
            }
            if (!supports(dimension, level)) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "维度「" + dimension.dimensionLabel() + "」不支持「" + levelLabel(dimension, level) + "」档");
            }
            List<Long> values = normalizeValues(update.values());
            if (!DataScopeLevel.requiresValues(level)) {
                if (!values.isEmpty()) {
                    throw new BusinessException(ResultCode.BAD_REQUEST,
                        "选择「" + levelLabel(dimension, level) + "」时不能再指定节点");
                }
                replaceRows(roleId, resolvedInstitutionId, dimension.dimensionKey(), level, List.of(ANCHOR_VALUE));
                continue;
            }
            if (values.isEmpty()) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "自定义范围至少要选择一个节点");
            }
            if (values.contains(ANCHOR_VALUE)) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "自定义范围不能包含「全部」节点");
            }
            dimension.validate(resolvedInstitutionId, values);
            replaceRows(roleId, resolvedInstitutionId, dimension.dimensionKey(), level, values);
        }
    }

    @Override
    public RoleSchemeResolution describeScheme(Long roleId, String schemeCode) {
        return schemeService.describe(schemeCode, roleId);
    }

    @Override
    @Transactional
    public void updateRoleScheme(Long roleId, String schemeCode) {
        RoleEntity role = requireRole(roleId);
        String normalized = schemeCode == null || schemeCode.isBlank()
            ? null
            : schemeCode.trim().toUpperCase(Locale.ROOT);
        if (normalized != null && !schemeService.existsActive(normalized)) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "数据范围方案不存在或已停用：" + schemeCode);
        }
        if (Objects.equals(role.getDataScopeScheme(), normalized)) {
            return;
        }
        role.setDataScopeScheme(normalized);
        roleMapper.updateById(role);
        // 方案变化后清理不再属于新方案的授权行：运行时不会读取它们，留着只会让下次改回来时“复活”旧配置
        RoleSchemeResolution scheme = schemeService.resolveForRole(roleId);
        if (scheme.legacyAll()) {
            return;
        }
        List<String> keep = scheme.dimensionKeys();
        if (keep == null || keep.isEmpty()) {
            roleDataScopeMapper.physicalDeleteAllByRole(roleId);
        } else {
            roleDataScopeMapper.physicalDeleteExcept(roleId, keep);
        }
    }

    private boolean supports(RoleDataScopeDimension dimension, String level) {
        List<RoleDataScopeLevel> levels = dimension.levels();
        return levels != null && levels.stream().anyMatch(item -> level.equals(item.code()));
    }

    /** 维度自己声明的档位中文名优先（如班级维度的 RELATED 叫「本人任教班级」），缺失时回落通用名。 */
    private String levelLabel(RoleDataScopeDimension dimension, String level) {
        List<RoleDataScopeLevel> levels = dimension.levels();
        if (levels != null) {
            for (RoleDataScopeLevel item : levels) {
                if (level.equals(item.code()) && item.label() != null && !item.label().isBlank()) {
                    return item.label();
                }
            }
        }
        return DataScopeLevel.defaultLabel(level);
    }

    private void replaceRows(Long roleId, Long institutionId, String scopeType, String scopeLevel,
                             List<Long> values) {
        roleDataScopeMapper.physicalDelete(roleId, institutionId, scopeType);
        for (Long value : values) {
            RoleDataScopeEntity entity = new RoleDataScopeEntity();
            entity.setRoleId(roleId);
            entity.setInstitutionId(institutionId);
            entity.setScopeType(scopeType);
            entity.setScopeValue(value);
            entity.setScopeLevel(scopeLevel);
            entity.setDeleted(Boolean.FALSE);
            roleDataScopeMapper.insert(entity);
        }
    }

    private List<RoleDataScopeEntity> rows(Long roleId, Long institutionId, String scopeType) {
        return roleDataScopeMapper.selectList(new LambdaQueryWrapper<RoleDataScopeEntity>()
            .eq(RoleDataScopeEntity::getRoleId, roleId)
            .eq(RoleDataScopeEntity::getInstitutionId, institutionId)
            .eq(RoleDataScopeEntity::getScopeType, scopeType));
    }

    private List<Long> normalizeValues(List<Long> values) {
        if (values == null) {
            return List.of();
        }
        return values.stream()
            .filter(Objects::nonNull)
            .distinct()
            .toList();
    }

    /**
     * 机构口径：普通用户只能操作自己所属机构；平台管理员可以为任意已存在机构配置。
     * 范围按「角色 + 机构」存储，避免全局角色在 A 机构配置后锁死 B 机构持有人。
     */
    private Long resolveInstitution(Long requestedInstitutionId) {
        AuthenticatedUser user = AuthContext.requireUser();
        Long current = user.orgId();
        if (requestedInstitutionId == null) {
            if (current == null) {
                throw new BusinessException(ResultCode.FORBIDDEN,
                    "当前登录账号未归属任何机构，无法配置数据范围");
            }
            return current;
        }
        if (Objects.equals(requestedInstitutionId, current)) {
            return current;
        }
        if (user.roles() != null && user.roles().contains(PLATFORM_ADMIN_ROLE)) {
            InstitutionEntity institution = institutionMapper.selectById(requestedInstitutionId);
            if (institution == null) {
                throw new BusinessException(ResultCode.NOT_FOUND,
                    "机构不存在：" + requestedInstitutionId);
            }
            return requestedInstitutionId;
        }
        throw new BusinessException(ResultCode.FORBIDDEN, "无权配置其他机构的数据范围");
    }

    private RoleEntity requireRole(Long roleId) {
        RoleEntity role = roleMapper.selectById(roleId);
        if (role == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "角色不存在：" + roleId);
        }
        return role;
    }
}
