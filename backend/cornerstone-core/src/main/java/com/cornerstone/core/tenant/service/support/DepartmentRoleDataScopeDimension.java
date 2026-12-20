package com.cornerstone.core.tenant.service.support;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.auth.scope.DataScopeLevel;
import com.cornerstone.core.auth.scope.RoleDataScopeDimension;
import com.cornerstone.core.auth.scope.RoleDataScopeLevel;
import com.cornerstone.core.auth.scope.RoleDataScopeOption;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.status.CommonStatus;
import com.cornerstone.core.tenant.domain.DepartmentEntity;
import com.cornerstone.core.tenant.mapper.DepartmentMapper;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Component;

/**
 * 部门数据范围维度：六档全开。
 *
 * <p>除「自定义」外都不需要选节点——档位以登录用户为锚点（本人机构 / 本人部门 / 本人账号），
 * 查询时按物化路径展开。只有「自定义」把勾选的部门写进授权行。</p>
 *
 * <p>选项按机构过滤：部门树不跨机构，勾选兄弟机构的部门等于绕过组织边界，
 * 保存前 {@link #validate} 会再次拒绝。</p>
 */
@Component("departmentRoleDataScopeDimension")
public class DepartmentRoleDataScopeDimension implements RoleDataScopeDimension {

    private final DepartmentMapper departmentMapper;

    public DepartmentRoleDataScopeDimension(DepartmentMapper departmentMapper) {
        this.departmentMapper = departmentMapper;
    }

    @Override
    public String dimensionKey() {
        return DepartmentScopeGuard.DIMENSION_KEY;
    }

    @Override
    public String dimensionLabel() {
        return "可访问部门";
    }

    @Override
    public int order() {
        return 20;
    }

    @Override
    public List<RoleDataScopeLevel> levels() {
        return List.of(
            new RoleDataScopeLevel(DataScopeLevel.ALL, "企业级", Boolean.FALSE),
            new RoleDataScopeLevel(DataScopeLevel.ORG_AND_BELOW, "企业及以下级", Boolean.FALSE),
            new RoleDataScopeLevel(DataScopeLevel.DEPT, "部门级", Boolean.FALSE),
            new RoleDataScopeLevel(DataScopeLevel.DEPT_AND_BELOW, "部门及以下级", Boolean.FALSE),
            new RoleDataScopeLevel(DataScopeLevel.SELF, "个人级", Boolean.FALSE),
            new RoleDataScopeLevel(DataScopeLevel.CUSTOM, "自定义", Boolean.TRUE)
        );
    }

    @Override
    public List<RoleDataScopeOption> options(Long institutionId) {
        if (institutionId == null) {
            return List.of();
        }
        return departmentMapper.selectList(new LambdaQueryWrapper<DepartmentEntity>()
                .eq(DepartmentEntity::getInstitutionId, institutionId)
                .orderByAsc(DepartmentEntity::getDeptLevel)
                .orderByAsc(DepartmentEntity::getSortNo)
                .orderByAsc(DepartmentEntity::getDeptCode))
            .stream()
            .map(row -> new RoleDataScopeOption(
                row.getId(),
                row.getDeptCode(),
                row.getDeptName(),
                row.getStatus(),
                // 停用部门仍返回，便于从已授权列表里移除；前端置灰
                row.getStatus() == null || !CommonStatus.DISABLED.equalsIgnoreCase(row.getStatus()),
                row.getParentId()))
            .toList();
    }

    /** 自定义档只能勾选当前机构下的部门。 */
    @Override
    public void validate(Long institutionId, Collection<Long> values) {
        List<Long> distinct = values == null ? List.of()
            : values.stream().filter(Objects::nonNull).distinct().toList();
        if (institutionId == null || distinct.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "指定部门不能为空");
        }
        List<DepartmentEntity> rows = departmentMapper.selectList(new LambdaQueryWrapper<DepartmentEntity>()
            .eq(DepartmentEntity::getInstitutionId, institutionId)
            .in(DepartmentEntity::getId, distinct));
        if (rows.size() != distinct.size()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "所选部门不属于当前机构或已删除");
        }
    }
}
