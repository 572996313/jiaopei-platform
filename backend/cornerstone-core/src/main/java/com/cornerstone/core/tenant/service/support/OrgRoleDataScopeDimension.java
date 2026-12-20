package com.cornerstone.core.tenant.service.support;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.auth.scope.DataScopeLevel;
import com.cornerstone.core.auth.scope.RoleDataScopeDimension;
import com.cornerstone.core.auth.scope.RoleDataScopeLevel;
import com.cornerstone.core.auth.scope.RoleDataScopeOption;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.status.CommonStatus;
import com.cornerstone.core.tenant.domain.InstitutionEntity;
import com.cornerstone.core.tenant.mapper.InstitutionMapper;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Component;

/**
 * 组织数据范围维度：本机构 / 本机构及下级 / 指定组织。
 *
 * <p>「本机构」在组织维度里等价于企业级——业务表本来就按登录机构收口，不额外收窄；
 * 「本机构及下级」把下级组织的数据一并纳入；「指定组织」由管理员显式勾选子树内的节点。</p>
 */
@Component("orgRoleDataScopeDimension")
public class OrgRoleDataScopeDimension implements RoleDataScopeDimension {

    private final InstitutionMapper institutionMapper;

    public OrgRoleDataScopeDimension(InstitutionMapper institutionMapper) {
        this.institutionMapper = institutionMapper;
    }

    @Override
    public String dimensionKey() {
        return OrgScopeGuard.DIMENSION_KEY;
    }

    @Override
    public String dimensionLabel() {
        return "可访问组织";
    }

    @Override
    public int order() {
        return 10;
    }

    @Override
    public List<RoleDataScopeLevel> levels() {
        return List.of(
            new RoleDataScopeLevel(DataScopeLevel.ALL, "本机构", Boolean.FALSE),
            new RoleDataScopeLevel(DataScopeLevel.ORG_AND_BELOW, "本机构及下级", Boolean.FALSE),
            new RoleDataScopeLevel(DataScopeLevel.CUSTOM, "指定组织", Boolean.TRUE)
        );
    }

    @Override
    public List<RoleDataScopeOption> options(Long institutionId) {
        if (institutionId == null) {
            return List.of();
        }
        InstitutionEntity self = institutionMapper.selectById(institutionId);
        if (self == null || Boolean.TRUE.equals(self.getDeleted())) {
            return List.of();
        }
        String selfPath = self.getOrgPath();
        LambdaQueryWrapper<InstitutionEntity> wrapper = new LambdaQueryWrapper<InstitutionEntity>()
            .orderByAsc(InstitutionEntity::getOrgLevel)
            .orderByAsc(InstitutionEntity::getSortNo)
            .orderByAsc(InstitutionEntity::getOrgCode);
        if (selfPath == null || selfPath.isBlank()) {
            // 迁移前的存量行没有路径，只能把自己当作唯一候选，避免 likeRight 拼出意外的全表条件
            wrapper.eq(InstitutionEntity::getId, institutionId);
        } else {
            wrapper.likeRight(InstitutionEntity::getOrgPath, selfPath);
        }
        return institutionMapper.selectList(wrapper).stream()
            .map(row -> new RoleDataScopeOption(
                row.getId(),
                row.getOrgCode(),
                row.getOrgName(),
                row.getStatus(),
                // 停用组织仍返回，便于从已授权列表里移除；前端置灰
                row.getStatus() == null || !CommonStatus.DISABLED.equalsIgnoreCase(row.getStatus()),
                row.getParentId()))
            .toList();
    }

    /**
     * 自定义档只能勾选「正在配置的这个机构」子树内的组织。
     *
     * <p>这一层不能只靠「节点存在」：否则本机构的管理员可以把自己的角色授权到兄弟机构，
     * 等于绕过组织边界。平台管理员同样按被配置机构的子树校验——他配置哪个机构，
     * 就只能在该机构内部授权，跨机构授权应到对应机构下配置。</p>
     */
    @Override
    public void validate(Long institutionId, Collection<Long> values) {
        List<Long> distinct = values == null ? List.of()
            : values.stream().filter(Objects::nonNull).distinct().toList();
        if (institutionId == null || distinct.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "指定组织不能为空");
        }
        InstitutionEntity root = institutionMapper.selectById(institutionId);
        if (root == null || Boolean.TRUE.equals(root.getDeleted())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "当前机构不存在或已删除");
        }
        List<InstitutionEntity> rows = institutionMapper.selectBatchIds(distinct);
        if (rows.size() != distinct.size()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "所选组织不存在或已删除");
        }
        String rootPath = root.getOrgPath();
        for (InstitutionEntity row : rows) {
            boolean inside;
            if (rootPath == null || rootPath.isBlank()) {
                // 没有路径时无法判断子树，只允许勾选自己
                inside = Objects.equals(row.getId(), institutionId);
            } else {
                inside = row.getOrgPath() != null && row.getOrgPath().startsWith(rootPath);
            }
            if (!inside) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "所选组织不在当前机构的组织树内");
            }
        }
    }
}
