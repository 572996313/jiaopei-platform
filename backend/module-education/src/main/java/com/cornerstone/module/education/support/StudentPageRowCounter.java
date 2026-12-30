package com.cornerstone.module.education.support;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.system.insight.DataScopeInsight;
import com.cornerstone.core.system.insight.PageRowCounter;
import com.cornerstone.module.education.domain.entity.StudentEntity;
import com.cornerstone.module.education.mapper.StudentMapper;
import org.springframework.stereotype.Component;

/**
 * 学员档案页的可见行数估算：与学员通用列表的前置校验 hook
 * {@code StudentVisibleListQueryGuard}（STUDENT_VISIBLE_GUARD）同口径
 * （机构 + 经名册 EXISTS 的校区 ∩ 班级）。
 */
@Component("studentPageRowCounter")
public class StudentPageRowCounter implements PageRowCounter {

    private final StudentMapper studentMapper;

    public StudentPageRowCounter(StudentMapper studentMapper) {
        this.studentMapper = studentMapper;
    }

    @Override
    public String menuCode() {
        return "education_students";
    }

    @Override
    public String rowLabel() {
        return "名学员";
    }

    @Override
    public Long count(DataScopeInsight insight) {
        LambdaQueryWrapper<StudentEntity> wrapper = new LambdaQueryWrapper<>();
        InsightScopeWrappers.applyInstitution(wrapper, StudentEntity::getInstitutionId, insight);
        EducationCampusScopeSupport.ScopeCondition condition = EducationCampusScopeSupport.staticCondition(
            insight.institutionId(), insight.values("CAMPUS"), insight.values("CLASS"));
        if (condition != null) {
            if (condition.denyAll()) {
                wrapper.apply("1 = 0");
            } else {
                wrapper.exists(condition.existsSql("jp_student.id"));
            }
        }
        return studentMapper.selectCount(wrapper);
    }
}
