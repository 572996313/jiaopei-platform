package com.cornerstone.module.education.support;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.system.insight.DataScopeInsight;
import com.cornerstone.core.system.insight.PageRowCounter;
import com.cornerstone.module.education.domain.entity.TeacherEntity;
import com.cornerstone.module.education.mapper.TeacherMapper;
import org.springframework.stereotype.Component;

/**
 * 教师档案页的可见行数估算：与 {@code TeacherServiceImpl} 列表守卫口径一致
 * （机构 + 校区白名单，NULL 视为机构通用可见；教师无班级维度）。
 */
@Component("teacherPageRowCounter")
public class TeacherPageRowCounter implements PageRowCounter {

    private final TeacherMapper teacherMapper;

    public TeacherPageRowCounter(TeacherMapper teacherMapper) {
        this.teacherMapper = teacherMapper;
    }

    @Override
    public String menuCode() {
        return "education_teachers";
    }

    @Override
    public String rowLabel() {
        return "名教师";
    }

    @Override
    public Long count(DataScopeInsight insight) {
        LambdaQueryWrapper<TeacherEntity> wrapper = new LambdaQueryWrapper<>();
        InsightScopeWrappers.applyInstitution(wrapper, TeacherEntity::getInstitutionId, insight);
        InsightScopeWrappers.applyWhitelistIncludingNull(wrapper, TeacherEntity::getCampusId,
            insight.values("CAMPUS"));
        return teacherMapper.selectCount(wrapper);
    }
}
