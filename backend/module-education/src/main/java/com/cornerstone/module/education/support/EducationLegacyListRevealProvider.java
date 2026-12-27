package com.cornerstone.module.education.support;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.cornerstone.core.auth.scope.DataScopeApplier;
import com.cornerstone.core.common.web.ExternalIdParser;
import com.cornerstone.core.system.list.LegacyListRevealProvider;
import com.cornerstone.module.education.domain.entity.StudentEntity;
import com.cornerstone.module.education.domain.entity.TeacherEntity;
import com.cornerstone.module.education.mapper.StudentMapper;
import com.cornerstone.module.education.mapper.TeacherMapper;
import com.cornerstone.module.organization.service.support.CampusScopeGuard;
import com.cornerstone.module.organization.service.support.InstitutionScopeGuard;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * 教务旧版列表资源的查看明文取行：教师档案与学员档案。
 *
 * <p>与 {@code TeacherServiceImpl.pageTeachers}/{@code StudentServiceImpl.pageStudents}
 * 复用同一套机构、校区、班级可见性与数据范围约束，避免只凭主键跨范围查看明文。</p>
 */
@Component
public class EducationLegacyListRevealProvider implements LegacyListRevealProvider {

    private static final Set<String> RESOURCE_CODES = Set.of(
        "education-teachers", "education-students");

    private final TeacherMapper teacherMapper;
    private final StudentMapper studentMapper;
    private final DataScopeApplier dataScopeApplier;

    public EducationLegacyListRevealProvider(TeacherMapper teacherMapper,
                                             StudentMapper studentMapper,
                                             DataScopeApplier dataScopeApplier) {
        this.teacherMapper = teacherMapper;
        this.studentMapper = studentMapper;
        this.dataScopeApplier = dataScopeApplier;
    }

    @Override
    public boolean supports(String resourceCode) {
        return resourceCode != null && RESOURCE_CODES.contains(resourceCode);
    }

    @Override
    public Class<?> entityType(String resourceCode) {
        return "education-students".equals(resourceCode) ? StudentEntity.class : TeacherEntity.class;
    }

    @Override
    public Object loadVisibleRow(String resourceCode, Long id, Map<String, String> params) {
        return "education-students".equals(resourceCode)
            ? loadVisibleStudent(id, params) : loadVisibleTeacher(id, params);
    }

    private TeacherEntity loadVisibleTeacher(Long id, Map<String, String> params) {
        QueryWrapper<TeacherEntity> wrapper = new QueryWrapper<>();
        wrapper.eq("id", id);
        Long institutionId = ExternalIdParser.parseOptional(param(params, "institutionId"), "institutionId");
        Long resolvedInstitutionId = InstitutionScopeGuard.resolveForQuery(institutionId, "教师");
        if (resolvedInstitutionId != null) {
            wrapper.eq("institution_id", resolvedInstitutionId);
        }
        Long campusId = ExternalIdParser.parseOptional(param(params, "campusId"), "campusId");
        if (campusId != null) {
            CampusScopeGuard.assertCampus(campusId, "教师");
            wrapper.eq("campus_id", campusId);
        }
        dataScopeApplier.apply(wrapper, EducationDataScopeResources.TEACHER);
        return teacherMapper.selectOne(wrapper);
    }

    private StudentEntity loadVisibleStudent(Long id, Map<String, String> params) {
        QueryWrapper<StudentEntity> wrapper = new QueryWrapper<>();
        wrapper.eq("id", id);
        Long institutionId = ExternalIdParser.parseOptional(param(params, "institutionId"), "institutionId");
        Long resolvedInstitutionId = InstitutionScopeGuard.resolveForQuery(institutionId, "学员");
        if (resolvedInstitutionId != null) {
            wrapper.eq("institution_id", resolvedInstitutionId);
        }
        EducationCampusScopeSupport.applyStudentVisible(wrapper);
        return studentMapper.selectOne(wrapper);
    }

    private static String param(Map<String, String> params, String name) {
        return params == null ? null : params.get(name);
    }
}
