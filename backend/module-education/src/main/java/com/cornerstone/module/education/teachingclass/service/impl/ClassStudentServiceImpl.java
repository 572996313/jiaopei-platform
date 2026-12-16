package com.cornerstone.module.education.teachingclass.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cornerstone.core.common.api.PageResult;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.model.PageSortSupport;
import com.cornerstone.core.common.model.QueryConditionSupport;
import com.cornerstone.core.common.model.QueryConditionSupport.FieldSpec;
import com.cornerstone.core.common.model.QueryConditionSupport.ValueType;
import com.cornerstone.module.education.domain.entity.ClassStudentEntity;
import com.cornerstone.module.education.domain.entity.ClassTypeEntity;
import com.cornerstone.module.education.domain.entity.CourseEntity;
import com.cornerstone.module.education.domain.entity.StudentEntity;
import com.cornerstone.module.education.domain.entity.TeachingClassEntity;
import com.cornerstone.module.education.mapper.ClassStudentMapper;
import com.cornerstone.module.education.mapper.ClassTypeMapper;
import com.cornerstone.module.education.mapper.CourseMapper;
import com.cornerstone.module.education.mapper.StudentMapper;
import com.cornerstone.module.education.mapper.TeachingClassMapper;
import com.cornerstone.module.education.support.DictValueValidator;
import com.cornerstone.module.education.support.EducationCampusScopeSupport;
import com.cornerstone.module.education.teachingclass.dto.ClassStudentCreateRequest;
import com.cornerstone.module.education.teachingclass.dto.ClassStudentPageQuery;
import com.cornerstone.module.education.teachingclass.dto.ClassStudentView;
import com.cornerstone.module.education.teachingclass.service.ClassStudentService;
import com.cornerstone.module.organization.service.support.CampusScopeGuard;
import com.cornerstone.module.organization.service.support.InstitutionScopeGuard;
import java.time.LocalDate;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ClassStudentServiceImpl implements ClassStudentService {

    /** 班级学员列表可排序字段:班级/学员是 ID 列,列表上显示的是名称,不参与排序 */
    private static final Map<String, SFunction<ClassStudentEntity, ?>> CLASS_STUDENT_SORTABLE = Map.of(
        "status", ClassStudentEntity::getStatus,
        "channel", ClassStudentEntity::getChannel,
        "joinedAt", ClassStudentEntity::getJoinedAt,
        "leftAt", ClassStudentEntity::getLeftAt,
        "remark", ClassStudentEntity::getRemark);

    /**
     * 名册页可配置查询字段白名单：客户端只能收窄，不能新增列。
     * 机构/校区不进白名单——那是强制范围，由 Service 前置收窄，客户端无权指定。
     * studentName 不在关系表上，走参数化子查询（见 {@link #studentNameSpec}）。
     */
    private static final Map<String, FieldSpec<ClassStudentEntity>> CLASS_STUDENT_CONDITIONS = Map.of(
        "classId", FieldSpec.column(ClassStudentEntity::getClassId, ValueType.LONG, "eq"),
        "studentId", FieldSpec.column(ClassStudentEntity::getStudentId, ValueType.LONG, "eq"),
        "status", FieldSpec.column(ClassStudentEntity::getStatus, ValueType.STRING, "eq", "in"),
        "channel", FieldSpec.column(ClassStudentEntity::getChannel, ValueType.STRING, "eq", "in"),
        "joinedAt", FieldSpec.column(ClassStudentEntity::getJoinedAt, ValueType.LOCAL_DATE, "gte", "lte"),
        "leftAt", FieldSpec.column(ClassStudentEntity::getLeftAt, ValueType.LOCAL_DATE, "gte", "lte"));

    private final ClassStudentMapper classStudentMapper;
    private final TeachingClassMapper teachingClassMapper;
    private final StudentMapper studentMapper;
    private final CourseMapper courseMapper;
    private final ClassTypeMapper classTypeMapper;
    private final DictValueValidator dictValueValidator;

    public ClassStudentServiceImpl(ClassStudentMapper classStudentMapper, TeachingClassMapper teachingClassMapper,
                                   StudentMapper studentMapper, CourseMapper courseMapper,
                                   ClassTypeMapper classTypeMapper, DictValueValidator dictValueValidator) {
        this.classStudentMapper = classStudentMapper;
        this.teachingClassMapper = teachingClassMapper;
        this.studentMapper = studentMapper;
        this.courseMapper = courseMapper;
        this.classTypeMapper = classTypeMapper;
        this.dictValueValidator = dictValueValidator;
    }

    @Override
    public List<ClassStudentEntity> listClassStudents(Long classId, Long studentId) {
        LambdaQueryWrapper<ClassStudentEntity> wrapper = new LambdaQueryWrapper<ClassStudentEntity>()
            .orderByAsc(ClassStudentEntity::getClassId)
            .orderByAsc(ClassStudentEntity::getStudentId);
        if (classId != null) {
            wrapper.eq(ClassStudentEntity::getClassId, classId);
        }
        if (studentId != null) {
            wrapper.eq(ClassStudentEntity::getStudentId, studentId);
        }
        EducationCampusScopeSupport.applyClassVisible(wrapper, ClassStudentEntity::getClassId);
        return classStudentMapper.selectList(wrapper);
    }

    @Override
    public PageResult<ClassStudentView> pageClassStudents(ClassStudentPageQuery query) {
        Long resolvedInstitutionId = InstitutionScopeGuard.resolveForQuery(query.getInstitutionId(), "班级学员");
        LambdaQueryWrapper<ClassStudentEntity> wrapper = new LambdaQueryWrapper<>();
        if (resolvedInstitutionId != null) {
            wrapper.eq(ClassStudentEntity::getInstitutionId, resolvedInstitutionId);
        }
        if (query.getClassId() != null) {
            wrapper.eq(ClassStudentEntity::getClassId, query.getClassId());
        }
        if (query.getStudentId() != null) {
            wrapper.eq(ClassStudentEntity::getStudentId, query.getStudentId());
        }
        if (query.getStatus() != null && !query.getStatus().isBlank()) {
            wrapper.eq(ClassStudentEntity::getStatus, query.getStatus().trim());
        }
        if (query.getCampusId() != null) {
            CampusScopeGuard.assertCampus(query.getCampusId(), "班级学员");
            // 班级学员关系表没有校区列,只能先按校区取班级 ID 再限定
            List<Long> campusClassIds = teachingClassMapper.selectList(new LambdaQueryWrapper<TeachingClassEntity>()
                    .select(TeachingClassEntity::getId)
                    .eq(resolvedInstitutionId != null, TeachingClassEntity::getInstitutionId, resolvedInstitutionId)
                    .eq(TeachingClassEntity::getCampusId, query.getCampusId()))
                .stream()
                .map(TeachingClassEntity::getId)
                .toList();
            if (campusClassIds.isEmpty()) {
                return new PageResult<>(List.of(), 0, query.getPage(), query.getPageSize());
            }
            wrapper.in(ClassStudentEntity::getClassId, campusClassIds);
        }
        // 客户端 campusId 只是额外筛选；受限角色即使不传也要按可访问班级收窄
        EducationCampusScopeSupport.applyClassVisible(wrapper, ClassStudentEntity::getClassId);
        // 强制范围应用完才追加客户端条件：conditions 只能收窄，不能放宽可见范围
        QueryConditionSupport.apply(wrapper, query.getConditions(),
            conditionSpecs(resolvedInstitutionId));
        if (!PageSortSupport.apply(wrapper, query, CLASS_STUDENT_SORTABLE, ClassStudentEntity::getId)) {
            wrapper.orderByAsc(ClassStudentEntity::getClassId).orderByAsc(ClassStudentEntity::getStudentId);
        }
        Page<ClassStudentEntity> page = classStudentMapper.selectPage(
            new Page<>(query.getPage(), query.getPageSize()), wrapper);
        return PageResult.of(page, toViews(page.getRecords()));
    }

    /**
     * 组装可查字段白名单：基础字段直接复用静态表，
     * 学员姓名是联表条件，需要带上已解析的机构范围一起收窄子查询。
     */
    private Map<String, FieldSpec<ClassStudentEntity>> conditionSpecs(Long institutionId) {
        Map<String, FieldSpec<ClassStudentEntity>> specs = new HashMap<>(CLASS_STUDENT_CONDITIONS);
        specs.put("studentName", FieldSpec.custom(ValueType.STRING,
            (wrapper, condition) -> wrapper.apply(studentNameSubquery(institutionId),
                studentNameSubqueryArgs(institutionId, condition.value())),
            "contains"));
        return specs;
    }

    /**
     * 学员姓名子查询：姓名在 jp_student 上，不落关系表。
     * 用参数化子查询而不是「先查 ID 再 in」，避免学员多时结果被截断而静默缺失；
     * 子查询显式带 deleted = 0（逻辑删除不作用于手写 SQL）与机构范围。
     */
    private String studentNameSubquery(Long institutionId) {
        return institutionId == null
            ? "student_id IN (SELECT id FROM jp_student WHERE deleted = 0 AND student_name LIKE {0})"
            : "student_id IN (SELECT id FROM jp_student WHERE deleted = 0 AND institution_id = {0}"
                + " AND student_name LIKE {1})";
    }

    /** 子查询绑定参数：手写 LIKE 片段要自己包 %…%，与 wrapper.like 的口径不同 */
    private Object[] studentNameSubqueryArgs(Long institutionId, String keyword) {
        String pattern = "%" + QueryConditionSupport.escapeLike(keyword) + "%";
        return institutionId == null
            ? new Object[] {pattern}
            : new Object[] {institutionId, pattern};
    }

    /** 批量回带班级、学员、课程与班型名称,前端分页列表无需再全量加载这些档案做名称回显 */
    private List<ClassStudentView> toViews(List<ClassStudentEntity> entities) {
        if (entities.isEmpty()) {
            return List.of();
        }
        Map<Long, TeachingClassEntity> classMap = loadByIds(entities.stream()
                .map(ClassStudentEntity::getClassId)
                .filter(Objects::nonNull)
                .distinct()
                .toList(), teachingClassMapper, TeachingClassEntity::getId);
        Map<Long, StudentEntity> studentMap = loadByIds(entities.stream()
                .map(ClassStudentEntity::getStudentId)
                .filter(Objects::nonNull)
                .distinct()
                .toList(), studentMapper, StudentEntity::getId);
        // 课程/班型挂在班级上且允许为空,按班级回带的 ID 再去重；空集合必须短路,
        // 否则 selectBatchIds(空) 会生成非法的 id IN ( )。
        Map<Long, CourseEntity> courseMap = loadByIds(entities.stream()
                .map(ClassStudentEntity::getClassId)
                .map(classMap::get)
                .filter(Objects::nonNull)
                .map(TeachingClassEntity::getCourseId)
                .filter(Objects::nonNull)
                .distinct()
                .toList(), courseMapper, CourseEntity::getId);
        Map<Long, ClassTypeEntity> classTypeMap = loadByIds(entities.stream()
                .map(ClassStudentEntity::getClassId)
                .map(classMap::get)
                .filter(Objects::nonNull)
                .map(TeachingClassEntity::getClassTypeId)
                .filter(Objects::nonNull)
                .distinct()
                .toList(), classTypeMapper, ClassTypeEntity::getId);
        return entities.stream()
            .map(entity -> {
                TeachingClassEntity teachingClass = classMap.get(entity.getClassId());
                StudentEntity student = studentMap.get(entity.getStudentId());
                CourseEntity course = teachingClass == null ? null : courseMap.get(teachingClass.getCourseId());
                ClassTypeEntity classType = teachingClass == null ? null : classTypeMap.get(teachingClass.getClassTypeId());
                return new ClassStudentView(
                    entity.getId(),
                    entity.getInstitutionId(),
                    entity.getClassId(),
                    teachingClass == null ? null : teachingClass.getClassCode(),
                    teachingClass == null ? null : teachingClass.getClassName(),
                    teachingClass == null ? null : teachingClass.getCourseId(),
                    course == null ? null : course.getCourseName(),
                    teachingClass == null ? null : teachingClass.getClassTypeId(),
                    classType == null ? null : classType.getTypeName(),
                    entity.getStudentId(),
                    student == null ? null : student.getStudentNo(),
                    student == null ? null : student.getStudentName(),
                    entity.getStatus(),
                    entity.getChannel(),
                    entity.getJoinedAt(),
                    entity.getLeftAt(),
                    entity.getRemark()
                );
            })
            .toList();
    }

    /** 按 ID 批量取实体并转 Map；空集合直接返回空 Map，避免 MyBatis-Plus 拼出 id IN ( ) */
    private static <E> Map<Long, E> loadByIds(List<Long> ids, BaseMapper<E> mapper,
                                              Function<E, Long> idGetter) {
        if (ids.isEmpty()) {
            return Collections.emptyMap();
        }
        return mapper.selectBatchIds(ids).stream()
            .collect(Collectors.toMap(idGetter, Function.identity()));
    }

    @Override
    public int countActiveStudents(Long institutionId, Long classId) {
        Long count = classStudentMapper.selectCount(new LambdaQueryWrapper<ClassStudentEntity>()
            .eq(institutionId != null, ClassStudentEntity::getInstitutionId, institutionId)
            .eq(ClassStudentEntity::getClassId, classId)
            .eq(ClassStudentEntity::getStatus, "active"));
        return count == null ? 0 : count.intValue();
    }

    @Override
    @Transactional
    public ClassStudentEntity createClassStudent(ClassStudentCreateRequest request) {
        TeachingClassEntity teachingClass = requireClass(request.classId());
        EducationCampusScopeSupport.assertClassWritable(teachingClass, "班级学员");
        StudentEntity student = requireStudent(request.studentId());
        Long institutionId = request.institutionId() == null ? teachingClass.getInstitutionId() : request.institutionId();
        if (!Objects.equals(teachingClass.getInstitutionId(), institutionId) || !Objects.equals(student.getInstitutionId(), institutionId)) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "班级「" + teachingClass.getClassCode() + "」与学员「" + student.getStudentNo() + "」必须属于同一机构");
        }
        if (request.leftAt() != null && request.joinedAt() != null && request.leftAt().isBefore(request.joinedAt())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "离开日期不能早于加入日期");
        }
        assertUniqueClassStudent(request.classId(), request.studentId(), teachingClass.getClassCode());
        int activeStudents = countActiveStudents(institutionId, request.classId());
        assertClassCapacity(teachingClass, activeStudents);

        ClassStudentEntity entity = new ClassStudentEntity();
        entity.setInstitutionId(institutionId);
        entity.setClassId(request.classId());
        entity.setStudentId(request.studentId());
        entity.setStatus(request.status() == null || request.status().isBlank() ? "active" : request.status());
        entity.setChannel(dictValueValidator.validate("enrollment_channel", "报名渠道", request.channel()));
        entity.setJoinedAt(request.joinedAt() == null ? LocalDate.now() : request.joinedAt());
        entity.setLeftAt(request.leftAt());
        entity.setRemark(request.remark());
        entity.setDeleted(Boolean.FALSE);
        try {
            classStudentMapper.insert(entity);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "该学员已加入此班级：" + teachingClass.getClassCode());
        }

        // 当前人数按在班学员关系重算，只统计 status=active 的记录，并顺带修复历史脏数据
        teachingClass.setCurrentStudents(countActiveStudents(institutionId, request.classId()));
        teachingClassMapper.updateById(teachingClass);
        return entity;
    }

    @Override
    @Transactional
    public void deleteClassStudent(Long id) {
        ClassStudentEntity existing = classStudentMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "班级学员关系不存在：" + id);
        }
        TeachingClassEntity owningClass = requireClass(existing.getClassId());
        EducationCampusScopeSupport.assertClassWritable(owningClass, "班级学员");
        classStudentMapper.deletePhysicallyById(id);
        TeachingClassEntity teachingClass = teachingClassMapper.selectById(existing.getClassId());
        if (teachingClass != null) {
            teachingClass.setCurrentStudents(countActiveStudents(existing.getInstitutionId(), existing.getClassId()));
            teachingClassMapper.updateById(teachingClass);
        }
    }

    private TeachingClassEntity requireClass(Long classId) {
        TeachingClassEntity teachingClass = teachingClassMapper.selectById(classId);
        if (teachingClass == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "班级不存在：" + classId);
        }
        return teachingClass;
    }

    private StudentEntity requireStudent(Long studentId) {
        StudentEntity student = studentMapper.selectById(studentId);
        if (student == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "学员不存在：" + studentId);
        }
        return student;
    }

    private void assertUniqueClassStudent(Long classId, Long studentId, String classCode) {
        Long count = classStudentMapper.selectCount(new LambdaQueryWrapper<ClassStudentEntity>()
            .eq(ClassStudentEntity::getClassId, classId)
            .eq(ClassStudentEntity::getStudentId, studentId));
        if (count != null && count > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "该学员已加入此班级：" + classCode);
        }
    }

    private void assertClassCapacity(TeachingClassEntity teachingClass, int activeStudents) {
        int capacity = teachingClass.getCapacityLimit() == null ? 0 : teachingClass.getCapacityLimit();
        if (capacity > 0 && activeStudents >= capacity) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "班级容量已满：" + teachingClass.getClassCode());
        }
    }
}
