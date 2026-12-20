package com.cornerstone.module.education.support;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.system.insight.DataScopeInsight;
import com.cornerstone.core.system.insight.PageRowCounter;
import com.cornerstone.module.education.domain.entity.TeachingClassEntity;
import com.cornerstone.module.education.mapper.TeachingClassMapper;
import org.springframework.stereotype.Component;

/**
 * 班级档案页的可见行数估算：与 {@code TeachingClassServiceImpl} 列表守卫口径一致
 * （机构 + 校区白名单 + 班级白名单）。
 */
@Component("classPageRowCounter")
public class ClassPageRowCounter implements PageRowCounter {

    private final TeachingClassMapper teachingClassMapper;

    public ClassPageRowCounter(TeachingClassMapper teachingClassMapper) {
        this.teachingClassMapper = teachingClassMapper;
    }

    @Override
    public String menuCode() {
        return "education_classes";
    }

    @Override
    public String rowLabel() {
        return "个班级";
    }

    @Override
    public Long count(DataScopeInsight insight) {
        LambdaQueryWrapper<TeachingClassEntity> wrapper = new LambdaQueryWrapper<>();
        InsightScopeWrappers.applyInstitution(wrapper, TeachingClassEntity::getInstitutionId, insight);
        InsightScopeWrappers.applyWhitelist(wrapper, TeachingClassEntity::getCampusId,
            insight.values("CAMPUS"));
        InsightScopeWrappers.applyWhitelist(wrapper, TeachingClassEntity::getId,
            insight.values("CLASS"));
        return teachingClassMapper.selectCount(wrapper);
    }
}
