package com.cornerstone.module.education.student.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cornerstone.core.common.api.PageResult;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.model.QueryDefinition;
import com.cornerstone.core.common.security.DataMasking;
import com.cornerstone.core.system.service.CodeRuleService;
import com.cornerstone.core.tenant.mapper.InstitutionMapper;
import com.cornerstone.module.education.domain.entity.StudentEntity;
import com.cornerstone.module.education.mapper.ClassStudentMapper;
import com.cornerstone.module.education.mapper.StudentMapper;
import com.cornerstone.module.education.mapper.TeachingClassMapper;
import com.cornerstone.module.education.student.dto.StudentCreateRequest;
import com.cornerstone.module.education.student.dto.StudentOptionView;
import com.cornerstone.module.education.student.dto.StudentPageQuery;
import com.cornerstone.module.education.student.dto.StudentUpdateRequest;
import com.cornerstone.module.education.student.service.StudentService;
import com.cornerstone.module.education.support.DictValueValidator;
import com.cornerstone.module.education.support.EducationCampusScopeSupport;
import com.cornerstone.module.organization.service.support.InstitutionScopeGuard;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StudentServiceImpl implements StudentService {

    /** 学员未选状态时的回落值，与 jp_student.status 的列默认值一致 */
    private static final String DEFAULT_STUDENT_STATUS = "studying";

    /**
     * 学员下拉单次返回的条数上限：一个机构的学员可以有几千条，全量下发会让前端一次性渲染同样数量的选项，
     * 所以下拉只给一屏，超出部分要求操作员输入关键字收窄。
     */
    private static final int STUDENT_OPTION_LIMIT = 30;

    /** 按 id 批量回查名称的上限：表格一屏几十行,200 条足够覆盖且不会把响应撑大 */
    private static final int STUDENT_LABEL_LIMIT = 200;

    /**
     * 分页查询能力：可查/可排字段与关键字候选集全部来自 {@link StudentEntity} 的注解，
     * 默认序保持「机构 → 学号」，并压主键保证翻页稳定。
     *
     * <p>机构范围与校区可见性不在这里声明：由 {@link InstitutionScopeGuard} 与
     * {@link EducationCampusScopeSupport#applyStudentVisible(QueryWrapper)} 先行应用。</p>
     */
    private static final QueryDefinition<StudentEntity> QUERY =
        QueryDefinition.of(StudentEntity.class)
            .defaultSorts(
                new QueryDefinition.SortKey("institutionId", true),
                new QueryDefinition.SortKey("studentNo", true));

    private final StudentMapper studentMapper;
    private final InstitutionMapper institutionMapper;
    private final DictValueValidator dictValueValidator;
    private final CodeRuleService codeRuleService;
    /** 学员没有 campus_id，写侧要经班级名册反查归属，读侧由 EducationCampusScopeSupport 用子查询收窄 */
    private final ClassStudentMapper classStudentMapper;
    private final TeachingClassMapper teachingClassMapper;

    public StudentServiceImpl(StudentMapper studentMapper, InstitutionMapper institutionMapper,
                              DictValueValidator dictValueValidator, CodeRuleService codeRuleService,
                              ClassStudentMapper classStudentMapper,
                              TeachingClassMapper teachingClassMapper) {
        this.studentMapper = studentMapper;
        this.institutionMapper = institutionMapper;
        this.dictValueValidator = dictValueValidator;
        this.codeRuleService = codeRuleService;
        this.classStudentMapper = classStudentMapper;
        this.teachingClassMapper = teachingClassMapper;
    }

    @Override
    public List<StudentEntity> listStudents(Long institutionId, String keyword) {
        Long resolvedInstitutionId = InstitutionScopeGuard.resolveForQuery(institutionId, "学员");
        LambdaQueryWrapper<StudentEntity> wrapper = new LambdaQueryWrapper<>();
        if (resolvedInstitutionId != null) {
            wrapper.eq(StudentEntity::getInstitutionId, resolvedInstitutionId);
        }
        EducationCampusScopeSupport.applyStudentVisible(wrapper);
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(w -> w
                .like(StudentEntity::getStudentName, keyword)
                .or()
                .like(StudentEntity::getStudentNo, keyword));
        }
        applyDefaultOrder(wrapper);
        return studentMapper.selectList(wrapper);
    }

    @Override
    public List<StudentOptionView> listStudentOptions(Long institutionId, String keyword, List<Long> ids) {
        Long resolvedInstitutionId = InstitutionScopeGuard.resolveForQuery(institutionId, "学员");
        LambdaQueryWrapper<StudentEntity> wrapper = new LambdaQueryWrapper<StudentEntity>()
            .select(StudentEntity::getId, StudentEntity::getStudentNo, StudentEntity::getStudentName);
        if (resolvedInstitutionId != null) {
            wrapper.eq(StudentEntity::getInstitutionId, resolvedInstitutionId);
        }
        EducationCampusScopeSupport.applyStudentVisible(wrapper);
        List<Long> distinctIds = ids == null ? List.of()
            : ids.stream().filter(Objects::nonNull).distinct().toList();
        String normalizedKeyword = normalizeToNull(keyword);
        if (!distinctIds.isEmpty()) {
            // 按 id 回查用于给表格行补名称，关键字让位，否则传了 ids 也可能一条都查不到
            wrapper.in(StudentEntity::getId, distinctIds);
        } else if (normalizedKeyword != null) {
            wrapper.and(w -> w
                .like(StudentEntity::getStudentName, normalizedKeyword)
                .or()
                .like(StudentEntity::getStudentNo, normalizedKeyword));
        }
        applyDefaultOrder(wrapper);
        wrapper.last("LIMIT " + (distinctIds.isEmpty() ? STUDENT_OPTION_LIMIT : STUDENT_LABEL_LIMIT));
        return studentMapper.selectList(wrapper).stream()
            .map(item -> new StudentOptionView(item.getId(), item.getStudentNo(), item.getStudentName()))
            .toList();
    }

    @Override
    public PageResult<StudentEntity> pageStudents(StudentPageQuery query) {
        Long resolvedInstitutionId = InstitutionScopeGuard.resolveForQuery(query.getInstitutionId(), "学员");
        QueryWrapper<StudentEntity> wrapper = QUERY.newWrapper();
        if (resolvedInstitutionId != null) {
            wrapper.eq(QUERY.column("institutionId"), resolvedInstitutionId);
        }
        // 学员没有 campus_id，可见性经班级名册子查询收窄；必须先于客户端条件应用
        EducationCampusScopeSupport.applyStudentVisible(wrapper);
        // 关键字候选集由实体注解声明（学号/姓名），客户端只能收窄
        QUERY.applyKeyword(wrapper, query.getKeyword(), query.getKeywordFields());
        String status = normalize(query.getStatus());
        if (status != null && !status.isBlank()) {
            wrapper.eq(QUERY.column("status"), status);
        }
        // 最后一步：客户端 conditions + 排序 + 默认序（含主键兜底）
        QUERY.apply(wrapper, query);
        Page<StudentEntity> page = studentMapper.selectPage(
            query.toPage(), wrapper);
        return PageResult.of(page, page.getRecords());
    }

    /** 列表与下拉共用默认排序（分页走 QUERY 的默认序） */
    private void applyDefaultOrder(LambdaQueryWrapper<StudentEntity> wrapper) {
        wrapper.orderByAsc(StudentEntity::getInstitutionId)
            .orderByAsc(StudentEntity::getStudentNo);
    }

    @Override
    public StudentEntity createStudent(StudentCreateRequest request) {
        InstitutionScopeGuard.assertOwn(request.institutionId(), "学员");
        requireInstitution(request.institutionId());
        if (request.birthday() != null && request.birthday().isAfter(LocalDate.now())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "出生日期不能晚于当前日期");
        }
        if (request.enrolledAt() != null && request.enrolledAt().isAfter(LocalDate.now())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "入学日期不能晚于当前日期");
        }

        String studentNo = codeRuleService.resolveForCreate("student", request.studentNo());
        assertUniqueStudentNo(request.institutionId(), studentNo, null);

        StudentEntity entity = new StudentEntity();
        entity.setInstitutionId(request.institutionId());
        entity.setStudentNo(studentNo);
        entity.setStudentName(normalize(request.studentName()));
        entity.setGender(dictValueValidator.validate("gender", "性别", request.gender()));
        entity.setBirthday(request.birthday());
        entity.setGuardianName(normalizeToNull(request.guardianName()));
        entity.setGuardianPhone(normalizeToNull(request.guardianPhone()));
        String status = dictValueValidator.validate("student_status", "学员状态", request.status());
        entity.setStatus(status == null ? DEFAULT_STUDENT_STATUS : status);
        entity.setEnrolledAt(request.enrolledAt());
        entity.setRemark(request.remark());
        entity.setDeleted(Boolean.FALSE);
        try {
            studentMapper.insert(entity);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "该机构下学员编号已存在：" + studentNo);
        }
        return entity;
    }

    @Override
    public StudentEntity updateStudent(Long id, StudentUpdateRequest request) {
        StudentEntity existing = requireStudent(id);
        InstitutionScopeGuard.assertOwn(existing.getInstitutionId(), "学员");
        EducationCampusScopeSupport.assertStudentWritable(
            classStudentMapper, teachingClassMapper, id);
        if (request.birthday() != null && request.birthday().isAfter(LocalDate.now())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "出生日期不能晚于当前日期");
        }
        if (request.enrolledAt() != null && request.enrolledAt().isAfter(LocalDate.now())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "入学日期不能晚于当前日期");
        }

        if (request.studentNo() != null && !request.studentNo().isBlank()) {
            String studentNo = normalize(request.studentNo());
            if (!Objects.equals(existing.getStudentNo(), studentNo)) {
                assertUniqueStudentNo(existing.getInstitutionId(), studentNo, id);
                existing.setStudentNo(studentNo);
            }
        }
        if (request.studentName() != null && !request.studentName().isBlank()) {
            existing.setStudentName(normalize(request.studentName()));
        }
        existing.setGender(dictValueValidator.validate("gender", "性别", request.gender()));
        existing.setBirthday(request.birthday());
        existing.setGuardianName(normalizeToNull(request.guardianName()));
        String guardianPhone = normalizeToNull(request.guardianPhone());
        // 列表掩码回填时保留原监护人电话，避免把 138****5678 写进库
        if (!DataMasking.isMasked(guardianPhone)) {
            existing.setGuardianPhone(guardianPhone);
        }
        String status = dictValueValidator.validate("student_status", "学员状态", request.status());
        existing.setStatus(status == null ? existing.getStatus() : status);
        existing.setEnrolledAt(request.enrolledAt());
        existing.setRemark(request.remark());
        try {
            studentMapper.updateById(existing);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "该机构下学员编号已存在：" + existing.getStudentNo());
        }
        return existing;
    }

    @Override
    public void deleteStudent(Long id) {
        deleteOne(id);
    }

    @Override
    @Transactional
    public void deleteBatch(List<Long> ids) {
        // 去重后逐条复用单删守卫；任一条失败抛异常，整批回滚
        for (Long id : new LinkedHashSet<>(ids)) {
            deleteOne(id);
        }
    }

    private void deleteOne(Long id) {
        StudentEntity existing = requireStudent(id);
        InstitutionScopeGuard.assertOwn(existing.getInstitutionId(), "学员");
        EducationCampusScopeSupport.assertStudentWritable(
            classStudentMapper, teachingClassMapper, id);
        // 与教师侧同口径：软删的同时解绑 user_id，否则账号被墓碑永久占着 uk_jp_student_user_id
        studentMapper.softDeleteAndUnlink(id);
    }

    private StudentEntity requireStudent(Long id) {
        StudentEntity entity = studentMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "学员不存在：" + id);
        }
        return entity;
    }

    private void requireInstitution(Long institutionId) {
        if (institutionMapper.selectById(institutionId) == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "机构不存在：" + institutionId);
        }
    }

    private void assertUniqueStudentNo(Long institutionId, String studentNo, Long excludeId) {
        LambdaQueryWrapper<StudentEntity> wrapper = new LambdaQueryWrapper<StudentEntity>()
            .eq(StudentEntity::getInstitutionId, institutionId)
            .eq(StudentEntity::getStudentNo, studentNo);
        if (excludeId != null) {
            wrapper.ne(StudentEntity::getId, excludeId);
        }
        Long count = studentMapper.selectCount(wrapper);
        if (count != null && count > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "该机构下学员编号已存在：" + studentNo);
        }
    }

    private String normalize(String value) {
        return value == null ? null : value.trim();
    }

    private String normalizeToNull(String value) {
        String normalized = normalize(value);
        return normalized == null || normalized.isBlank() ? null : normalized;
    }
}
