package com.cornerstone.module.education.student.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cornerstone.core.common.api.PageResult;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.model.QueryDefinition;
import com.cornerstone.core.common.status.CommonStatus;
import com.cornerstone.core.common.security.DataMasking;
import com.cornerstone.core.tenant.mapper.InstitutionMapper;
import com.cornerstone.module.education.domain.entity.StudentEntity;
import com.cornerstone.module.education.domain.entity.StudentParentEntity;
import com.cornerstone.module.education.mapper.StudentMapper;
import com.cornerstone.module.education.mapper.StudentParentMapper;
import com.cornerstone.module.education.student.dto.StudentParentCreateRequest;
import com.cornerstone.module.education.student.dto.StudentParentPageQuery;
import com.cornerstone.module.education.student.dto.StudentParentView;
import com.cornerstone.module.education.student.service.StudentParentService;
import com.cornerstone.module.education.support.ClassScopeGuard;
import com.cornerstone.module.education.support.DictValueValidator;
import com.cornerstone.module.education.support.EducationCampusScopeSupport;
import com.cornerstone.module.organization.service.support.CampusScopeGuard;
import com.cornerstone.module.organization.service.support.InstitutionScopeGuard;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

@Service
public class StudentParentServiceImpl implements StudentParentService {

    /**
     * 分页查询能力：可查/可排字段全部来自 {@link StudentParentEntity} 的注解，
     * 默认序保持「学员 → 主联系人优先 → 主键」，与列表/详情同口径。
     *
     * <p>机构范围与学员可见性不在这里声明：由 {@link InstitutionScopeGuard} 与
     * {@link EducationCampusScopeSupport#applyStudentIdVisible(QueryWrapper, String)} 先行应用。</p>
     */
    private static final QueryDefinition<StudentParentEntity> QUERY =
        QueryDefinition.of(StudentParentEntity.class)
            .defaultSorts(
                new QueryDefinition.SortKey("studentId", true),
                new QueryDefinition.SortKey("isPrimary", false),
                new QueryDefinition.SortKey("id", true));

    private final StudentParentMapper studentParentMapper;
    private final StudentMapper studentMapper;
    private final InstitutionMapper institutionMapper;
    private final DictValueValidator dictValueValidator;

    public StudentParentServiceImpl(StudentParentMapper studentParentMapper, StudentMapper studentMapper,
                                    InstitutionMapper institutionMapper, DictValueValidator dictValueValidator) {
        this.studentParentMapper = studentParentMapper;
        this.studentMapper = studentMapper;
        this.institutionMapper = institutionMapper;
        this.dictValueValidator = dictValueValidator;
    }

    @Override
    public List<StudentParentEntity> listStudentParents(Long institutionId, Long studentId) {
        Long scopedInstitutionId = InstitutionScopeGuard.resolveForQuery(institutionId, "家长档案");
        LambdaQueryWrapper<StudentParentEntity> wrapper = new LambdaQueryWrapper<>();
        if (scopedInstitutionId != null) {
            wrapper.eq(StudentParentEntity::getInstitutionId, scopedInstitutionId);
        }
        if (studentId != null) {
            wrapper.eq(StudentParentEntity::getStudentId, studentId);
        }
        EducationCampusScopeSupport.applyStudentIdVisible(wrapper, StudentParentEntity::getStudentId);
        applyDefaultOrder(wrapper);
        return studentParentMapper.selectList(wrapper);
    }

    /** 列表与分页共用默认排序:同一学员内主监护人排前 */
    private void applyDefaultOrder(LambdaQueryWrapper<StudentParentEntity> wrapper) {
        wrapper.orderByAsc(StudentParentEntity::getStudentId)
            .orderByDesc(StudentParentEntity::getIsPrimary)
            .orderByAsc(StudentParentEntity::getId);
    }

    @Override
    public PageResult<StudentParentView> pageStudentParents(StudentParentPageQuery query) {
        Long scopedInstitutionId = InstitutionScopeGuard.resolveForQuery(query.getInstitutionId(), "家长档案");
        QueryWrapper<StudentParentEntity> wrapper = QUERY.newWrapper();
        if (scopedInstitutionId != null) {
            wrapper.eq(QUERY.column("institutionId"), scopedInstitutionId);
        }
        if (query.getStudentId() != null) {
            wrapper.eq(QUERY.column("studentId"), query.getStudentId());
        }
        // 只带 student_id 的关系表按学员可见性收窄；必须先于客户端条件应用
        EducationCampusScopeSupport.applyStudentIdVisible(wrapper, QUERY.column("studentId"));
        // 最后一步：客户端 conditions + 排序 + 默认序（含主键兜底）
        QUERY.apply(wrapper, query);
        Page<StudentParentEntity> page = studentParentMapper.selectPage(
            query.toPage(), wrapper);
        return PageResult.of(page, toViews(page.getRecords()));
    }

    /** 批量回带学员名称,前端分页列表无需再全量加载学员做名称回显 */
    private List<StudentParentView> toViews(List<StudentParentEntity> entities) {
        if (entities.isEmpty()) {
            return List.of();
        }
        Map<Long, StudentEntity> studentMap = studentMapper.selectBatchIds(entities.stream()
                .map(StudentParentEntity::getStudentId)
                .filter(Objects::nonNull)
                .distinct()
                .toList())
            .stream()
            .collect(Collectors.toMap(StudentEntity::getId, Function.identity()));
        return entities.stream()
            .map(entity -> {
                StudentEntity student = studentMap.get(entity.getStudentId());
                return new StudentParentView(
                    entity.getId(),
                    entity.getInstitutionId(),
                    entity.getStudentId(),
                    student == null ? null : student.getStudentNo(),
                    student == null ? null : student.getStudentName(),
                    entity.getParentName(),
                    entity.getRelationType(),
                    entity.getParentPhone(),
                    entity.getWechatNo(),
                    entity.getAlipayPhone(),
                    entity.getIsPrimary(),
                    entity.getIsEmergencyContact(),
                    entity.getStatus(),
                    entity.getRemark()
                );
            })
            .toList();
    }

    @Override
    public StudentParentEntity createStudentParent(StudentParentCreateRequest request) {
        return saveStudentParent(null, request);
    }

    @Override
    public StudentParentEntity updateStudentParent(Long id, StudentParentCreateRequest request) {
        requireStudentParent(id);
        return saveStudentParent(id, request);
    }

    @Override
    public void deleteStudentParent(Long id) {
        StudentParentEntity entity = requireStudentParent(id);
        StudentEntity student = studentMapper.selectById(entity.getStudentId());
        if (student != null) {
            assertStudentVisible(student.getId());
        }
        studentParentMapper.deleteById(id);
        if (student != null) {
            StudentParentEntity currentPrimary = syncPrimaryParent(student.getId());
            syncStudentGuardian(student, currentPrimary);
        }
    }

    private StudentParentEntity saveStudentParent(Long id, StudentParentCreateRequest request) {
        requireInstitution(request.institutionId());
        StudentEntity student = requireStudentInInstitution(request.studentId(), request.institutionId());

        StudentParentEntity existing = id == null ? null : requireStudentParent(id);
        String parentPhone = normalizeToNull(request.parentPhone());
        if (existing != null && DataMasking.isMasked(parentPhone)) {
            parentPhone = existing.getParentPhone();
        }
        if (parentPhone != null) {
            assertUniqueParentPhone(request.studentId(), parentPhone, id);
        }
        if (Boolean.TRUE.equals(request.isPrimary())) {
            demoteOtherPrimaryParents(request.studentId(), id);
        }

        StudentParentEntity entity = existing == null ? new StudentParentEntity() : existing;
        entity.setId(id);
        entity.setInstitutionId(request.institutionId());
        entity.setStudentId(request.studentId());
        entity.setParentName(request.parentName().trim());
        entity.setRelationType(dictValueValidator.validate("parent_relation", "家长关系", request.relationType()));
        entity.setParentPhone(parentPhone);
        entity.setWechatNo(normalizeToNull(request.wechatNo()));
        String alipayPhone = normalizeToNull(request.alipayPhone());
        if (existing != null && DataMasking.isMasked(alipayPhone)) {
            alipayPhone = existing.getAlipayPhone();
        }
        entity.setAlipayPhone(alipayPhone);
        entity.setIsPrimary(Boolean.TRUE.equals(request.isPrimary()));
        entity.setIsEmergencyContact(Boolean.TRUE.equals(request.isEmergencyContact()));
        // 状态走基座 CommonStatus 的启停两档口径（后端只收 active/disabled，留空按启用）；非法值报错，不再放行
        entity.setStatus(CommonStatus.requireValidOrDefault("家长联系人状态", request.status()));
        entity.setRemark(request.remark());
        if (id == null) {
            entity.setDeleted(Boolean.FALSE);
            try {
                studentParentMapper.insert(entity);
            } catch (DuplicateKeyException exception) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "该学员下家长联系电话已存在：" + parentPhone);
            }
        } else {
            studentParentMapper.updateById(entity);
        }
        StudentParentEntity currentPrimary = syncPrimaryParent(student.getId());
        syncStudentGuardian(student, currentPrimary);
        return entity;
    }

    private void requireInstitution(Long institutionId) {
        if (institutionMapper.selectById(institutionId) == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "机构不存在：" + institutionId);
        }
    }

    private StudentEntity requireStudentInInstitution(Long studentId, Long institutionId) {
        StudentEntity student = studentMapper.selectById(studentId);
        if (student == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "学员不存在：" + studentId);
        }
        if (!Objects.equals(student.getInstitutionId(), institutionId)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "学员不属于该机构：" + student.getStudentNo());
        }
        assertStudentVisible(studentId);
        return student;
    }

    /** 与学员列表同口径：没有任何班级落在可访问校区 ∩ 班级白名单的学员，对外表现为"不存在"。 */
    private void assertStudentVisible(Long studentId) {
        if (!CampusScopeGuard.restricted() && !ClassScopeGuard.restricted()) {
            return;
        }
        LambdaQueryWrapper<StudentEntity> wrapper = new LambdaQueryWrapper<StudentEntity>()
            .eq(StudentEntity::getId, studentId);
        EducationCampusScopeSupport.applyStudentVisible(wrapper);
        Long visible = studentMapper.selectCount(wrapper);
        if (visible == null || visible == 0) {
            throw new BusinessException(ResultCode.NOT_FOUND, "学员不存在：" + studentId);
        }
    }

    private void assertUniqueParentPhone(Long studentId, String parentPhone, Long excludeId) {
        String encryptedPhone = com.cornerstone.core.common.security.SensitiveCipher.current()
            .encryptDeterministic(parentPhone);
        LambdaQueryWrapper<StudentParentEntity> wrapper = new LambdaQueryWrapper<StudentParentEntity>()
            .eq(StudentParentEntity::getStudentId, studentId)
            .eq(StudentParentEntity::getParentPhone, encryptedPhone);
        if (excludeId != null) {
            wrapper.ne(StudentParentEntity::getId, excludeId);
        }
        Long count = studentParentMapper.selectCount(wrapper);
        if (count != null && count > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "该学员下家长联系电话已存在：" + parentPhone);
        }
    }

    private void demoteOtherPrimaryParents(Long studentId, Long excludeId) {
        LambdaQueryWrapper<StudentParentEntity> wrapper = new LambdaQueryWrapper<StudentParentEntity>()
            .eq(StudentParentEntity::getStudentId, studentId)
            .eq(StudentParentEntity::getIsPrimary, Boolean.TRUE);
        if (excludeId != null) {
            wrapper.ne(StudentParentEntity::getId, excludeId);
        }
        List<StudentParentEntity> existingPrimaryParents = studentParentMapper.selectList(wrapper);
        for (StudentParentEntity existingPrimaryParent : existingPrimaryParents) {
            existingPrimaryParent.setIsPrimary(Boolean.FALSE);
            studentParentMapper.updateById(existingPrimaryParent);
        }
    }

    private StudentParentEntity syncPrimaryParent(Long studentId) {
        StudentParentEntity primaryParent = studentParentMapper.selectOne(new LambdaQueryWrapper<StudentParentEntity>()
            .eq(StudentParentEntity::getStudentId, studentId)
            .eq(StudentParentEntity::getIsPrimary, Boolean.TRUE)
            .last("LIMIT 1"));
        if (primaryParent != null) {
            return primaryParent;
        }

        StudentParentEntity fallbackParent = studentParentMapper.selectOne(new LambdaQueryWrapper<StudentParentEntity>()
            .eq(StudentParentEntity::getStudentId, studentId)
            .eq(StudentParentEntity::getStatus, CommonStatus.ACTIVE)
            .orderByAsc(StudentParentEntity::getId)
            .last("LIMIT 1"));
        if (fallbackParent != null) {
            fallbackParent.setIsPrimary(Boolean.TRUE);
            studentParentMapper.updateById(fallbackParent);
        }
        return fallbackParent;
    }

    private void syncStudentGuardian(StudentEntity student, StudentParentEntity currentPrimary) {
        String guardianName = currentPrimary == null ? null : currentPrimary.getParentName();
        String guardianPhone = currentPrimary == null ? null : currentPrimary.getParentPhone();
        if (!Objects.equals(student.getGuardianName(), guardianName)
            || !Objects.equals(student.getGuardianPhone(), guardianPhone)) {
            student.setGuardianName(guardianName);
            student.setGuardianPhone(guardianPhone);
            studentMapper.updateById(student);
        }
    }

    private StudentParentEntity requireStudentParent(Long id) {
        StudentParentEntity entity = studentParentMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "家长联系人不存在：" + id);
        }
        return entity;
    }

    private String normalizeToNull(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim();
        return normalized.isEmpty() ? null : normalized;
    }
}
