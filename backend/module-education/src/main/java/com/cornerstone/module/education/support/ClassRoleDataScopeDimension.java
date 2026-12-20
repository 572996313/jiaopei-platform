package com.cornerstone.module.education.support;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.auth.scope.DataScopeLevel;
import com.cornerstone.core.auth.scope.RoleDataScopeDimension;
import com.cornerstone.core.auth.scope.RoleDataScopeLevel;
import com.cornerstone.core.auth.scope.RoleDataScopeOption;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.status.CommonStatus;
import com.cornerstone.module.education.domain.entity.TeachingClassEntity;
import com.cornerstone.module.education.mapper.TeachingClassMapper;
import com.cornerstone.module.organization.domain.entity.CampusEntity;
import com.cornerstone.module.organization.mapper.CampusMapper;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Component;

/**
 * 班级数据范围维度：开放「全部班级」「本人任教班级」「指定班级」。
 *
 * <p>「全部班级」等价于企业级，档位码沿用 {@code ALL}；「本人任教班级」是动态关联档
 * （{@code RELATED}），不保存班级节点，每次请求由 {@link ClassRoleDataScopeExpander} 按
 * {@code jp_class_teacher} 现算（主讲/助教/代课有效关系都算），换班立即生效；
 * 只有「指定班级」把勾选的班级写进授权行。</p>
 *
 * <p>选项按校区分组返回：班级动辄几百个，平铺下拉很难找。校区节点 {@code selectable=false}，
 * 前端树形选择里只当分组标题，不会被当成可授权的班级。</p>
 *
 * <p>停用的班级仍返回、但标记为不可新选，便于管理员从已授权列表里移除；
 * 与校区维度把不可用校区置灰的方式一致。</p>
 */
@Component("classRoleDataScopeDimension")
public class ClassRoleDataScopeDimension implements RoleDataScopeDimension {

    private final TeachingClassMapper teachingClassMapper;
    private final CampusMapper campusMapper;

    public ClassRoleDataScopeDimension(TeachingClassMapper teachingClassMapper, CampusMapper campusMapper) {
        this.teachingClassMapper = teachingClassMapper;
        this.campusMapper = campusMapper;
    }

    @Override
    public String dimensionKey() {
        return ClassScopeGuard.DIMENSION_KEY;
    }

    @Override
    public String dimensionLabel() {
        return "可访问班级";
    }

    @Override
    public int order() {
        return 40;
    }

    @Override
    public List<RoleDataScopeLevel> levels() {
        return List.of(
            new RoleDataScopeLevel(DataScopeLevel.ALL, "全部班级", Boolean.FALSE),
            new RoleDataScopeLevel(DataScopeLevel.RELATED, "本人任教班级", Boolean.FALSE,
                "按登录账号绑定的教师档案自动计算：班级任课关系里主讲、助教、代课中状态启用且未离开的班级；"
                    + "换班或加任课后立即生效，无需重新登录"),
            new RoleDataScopeLevel(DataScopeLevel.CUSTOM, "指定班级", Boolean.TRUE)
        );
    }

    @Override
    public List<RoleDataScopeOption> options(Long institutionId) {
        if (institutionId == null) {
            return List.of();
        }
        List<CampusEntity> campuses = campusMapper.selectList(new LambdaQueryWrapper<CampusEntity>()
            .eq(CampusEntity::getInstitutionId, institutionId)
            .orderByAsc(CampusEntity::getSortNo)
            .orderByAsc(CampusEntity::getCampusCode));
        List<TeachingClassEntity> classes = teachingClassMapper.selectList(
            new LambdaQueryWrapper<TeachingClassEntity>()
                .eq(TeachingClassEntity::getInstitutionId, institutionId)
                .orderByAsc(TeachingClassEntity::getCampusId)
                .orderByAsc(TeachingClassEntity::getClassCode));

        Map<Long, CampusEntity> campusById = new LinkedHashMap<>();
        for (CampusEntity campus : campuses) {
            campusById.put(campus.getId(), campus);
        }

        List<RoleDataScopeOption> options = new ArrayList<>();
        // 先放校区节点，前端按 parentValue 组树时分组标题稳定在前；没有班级的校区不展示
        Map<Long, Boolean> campusHasClass = new LinkedHashMap<>();
        for (TeachingClassEntity teachingClass : classes) {
            Long campusId = teachingClass.getCampusId();
            if (campusId != null && campusById.containsKey(campusId)) {
                campusHasClass.put(campusId, Boolean.TRUE);
            }
        }
        for (CampusEntity campus : campuses) {
            if (!Boolean.TRUE.equals(campusHasClass.get(campus.getId()))) {
                continue;
            }
            options.add(new RoleDataScopeOption(
                campus.getId(),
                campus.getCampusCode(),
                campus.getCampusName(),
                campus.getStatus(),
                Boolean.FALSE));
        }
        for (TeachingClassEntity teachingClass : classes) {
            Long campusId = teachingClass.getCampusId();
            Long parentValue = campusId != null && campusById.containsKey(campusId) ? campusId : null;
            options.add(new RoleDataScopeOption(
                teachingClass.getId(),
                teachingClass.getClassCode(),
                teachingClass.getClassName(),
                teachingClass.getStatus(),
                // 停用班级仍返回，便于从已授权列表里移除；前端把它置灰
                teachingClass.getStatus() == null || !CommonStatus.DISABLED.equalsIgnoreCase(teachingClass.getStatus()),
                parentValue));
        }
        return options;
    }

    @Override
    public void validate(Long institutionId, Collection<Long> values) {
        List<Long> distinct = values == null ? List.of()
            : values.stream().filter(Objects::nonNull).distinct().toList();
        if (institutionId == null || distinct.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "指定班级不能为空");
        }
        Long owned = teachingClassMapper.selectCount(new LambdaQueryWrapper<TeachingClassEntity>()
            .eq(TeachingClassEntity::getInstitutionId, institutionId)
            .in(TeachingClassEntity::getId, distinct));
        if (owned == null || owned != distinct.size()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "所选班级不属于当前机构或已删除");
        }
    }
}
