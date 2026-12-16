package com.cornerstone.module.education.teachingclass.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cornerstone.core.auth.domain.RoleDataScopeEntity;
import com.cornerstone.core.auth.mapper.RoleDataScopeMapper;
import com.cornerstone.core.common.api.PageResult;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.model.QueryDefinition;
import com.cornerstone.core.system.service.CodeRuleService;
import com.cornerstone.core.tenant.mapper.InstitutionMapper;
import com.cornerstone.module.education.domain.entity.ClassStudentEntity;
import com.cornerstone.module.education.domain.entity.ClassTypeEntity;
import com.cornerstone.module.education.domain.entity.CourseEntity;
import com.cornerstone.module.education.domain.entity.TeacherEntity;
import com.cornerstone.module.education.domain.entity.TeachingClassEntity;
import com.cornerstone.module.education.mapper.ClassStudentMapper;
import com.cornerstone.module.education.mapper.ClassTypeMapper;
import com.cornerstone.module.education.mapper.CourseMapper;
import com.cornerstone.module.education.mapper.TeacherMapper;
import com.cornerstone.module.education.mapper.TeachingClassMapper;
import com.cornerstone.module.education.teachingclass.dto.ClassOptionView;
import com.cornerstone.module.education.teachingclass.dto.TeachingClassCreateRequest;
import com.cornerstone.module.education.teachingclass.dto.TeachingClassPageQuery;
import com.cornerstone.module.education.teachingclass.dto.TeachingClassPageView;
import com.cornerstone.module.education.teachingclass.service.ClassChangeNoticeService;
import com.cornerstone.module.education.teachingclass.service.ClassTeacherService;
import com.cornerstone.module.education.teachingclass.service.TeachingClassService;
import com.cornerstone.module.education.teachingclass.support.LessonTargetConverter;
import com.cornerstone.module.education.support.ClassScopeGuard;
import com.cornerstone.module.organization.domain.entity.CampusEntity;
import com.cornerstone.module.organization.domain.entity.TermEntity;
import com.cornerstone.module.organization.mapper.CampusMapper;
import com.cornerstone.module.organization.mapper.TermMapper;
import com.cornerstone.module.organization.service.support.CampusScopeGuard;
import com.cornerstone.module.organization.service.support.InstitutionScopeGuard;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TeachingClassServiceImpl implements TeachingClassService {

    /** 下拉一次最多给多少个班：够看够选就行，再多就是白画 DOM */
    private static final int CLASS_OPTION_LIMIT = 30;

    /** 按 id 批量回查名称时的上限：一屏课次/计划涉及的班级数量级，超出的按未找到处理 */
    private static final int CLASS_LABEL_LIMIT = 200;

    /**
     * 分页查询能力：可查/可排字段与关键字候选集来自 {@link TeachingClassEntity} 的
     * {@code @QueryField} 注解。默认序保持「班级编码」升序，翻页稳定性由主键兜底。
     * 机构/校区范围由守卫先行应用，客户端条件只能收窄。
     */
    private static final QueryDefinition<TeachingClassEntity> QUERY =
        QueryDefinition.of(TeachingClassEntity.class)
            .defaultSorts(new QueryDefinition.SortKey("classCode", true));

    private final TeachingClassMapper teachingClassMapper;
    private final InstitutionMapper institutionMapper;
    private final CampusMapper campusMapper;
    private final TermMapper termMapper;
    private final TeacherMapper teacherMapper;
    private final CourseMapper courseMapper;
    private final ClassTypeMapper classTypeMapper;
    private final ClassStudentMapper classStudentMapper;
    private final ClassChangeNoticeService classChangeNoticeService;
    private final ClassTeacherService classTeacherService;
    private final CodeRuleService codeRuleService;
    /** 删除班级前检查角色数据范围引用；纯单测构造可不传 */
    private final RoleDataScopeMapper roleDataScopeMapper;

    /** 纯单测构造：没有角色范围表时跳过删除前的引用检查。 */
    public TeachingClassServiceImpl(TeachingClassMapper teachingClassMapper, InstitutionMapper institutionMapper,
                                    CampusMapper campusMapper, TermMapper termMapper, TeacherMapper teacherMapper,
                                    CourseMapper courseMapper, ClassTypeMapper classTypeMapper,
                                    ClassStudentMapper classStudentMapper,
                                    ClassChangeNoticeService classChangeNoticeService,
                                    ClassTeacherService classTeacherService,
                                    CodeRuleService codeRuleService) {
        this(teachingClassMapper, institutionMapper, campusMapper, termMapper, teacherMapper,
            courseMapper, classTypeMapper, classStudentMapper, classChangeNoticeService,
            classTeacherService, codeRuleService, null);
    }

    @Autowired
    public TeachingClassServiceImpl(TeachingClassMapper teachingClassMapper, InstitutionMapper institutionMapper,
                                    CampusMapper campusMapper, TermMapper termMapper, TeacherMapper teacherMapper,
                                    CourseMapper courseMapper, ClassTypeMapper classTypeMapper,
                                    ClassStudentMapper classStudentMapper,
                                    ClassChangeNoticeService classChangeNoticeService,
                                    ClassTeacherService classTeacherService,
                                    CodeRuleService codeRuleService,
                                    RoleDataScopeMapper roleDataScopeMapper) {
        this.teachingClassMapper = teachingClassMapper;
        this.institutionMapper = institutionMapper;
        this.campusMapper = campusMapper;
        this.termMapper = termMapper;
        this.teacherMapper = teacherMapper;
        this.courseMapper = courseMapper;
        this.classTypeMapper = classTypeMapper;
        this.classStudentMapper = classStudentMapper;
        this.classChangeNoticeService = classChangeNoticeService;
        this.classTeacherService = classTeacherService;
        this.codeRuleService = codeRuleService;
        this.roleDataScopeMapper = roleDataScopeMapper;
    }

    @Override
    public List<TeachingClassEntity> listClasses(Long institutionId, Long campusId, Long termId) {
        LambdaQueryWrapper<TeachingClassEntity> wrapper = new LambdaQueryWrapper<TeachingClassEntity>()
            .orderByAsc(TeachingClassEntity::getInstitutionId)
            .orderByAsc(TeachingClassEntity::getCampusId)
            .orderByAsc(TeachingClassEntity::getClassCode);
        applyScope(wrapper, institutionId, campusId, termId);
        return teachingClassMapper.selectList(wrapper);
    }

    @Override
    public PageResult<TeachingClassPageView> pageClasses(TeachingClassPageQuery query) {
        Long resolvedInstitutionId = InstitutionScopeGuard.resolveForQuery(query.getInstitutionId(), "班级");
        QueryWrapper<TeachingClassEntity> wrapper = QUERY.newWrapper();
        if (resolvedInstitutionId != null) {
            wrapper.eq(QUERY.column("institutionId"), resolvedInstitutionId);
        }
        if (query.getCampusId() != null) {
            CampusScopeGuard.assertCampus(query.getCampusId(), "班级");
            wrapper.eq(QUERY.column("campusId"), query.getCampusId());
        }
        // 受限角色即使不传 campusId 也要按白名单收窄；先于客户端条件应用
        CampusScopeGuard.apply(wrapper, QUERY.column("campusId"));
        // 班级维度再叠一层：可见班级 = 校区允许的班级 ∩ 班级白名单
        ClassScopeGuard.apply(wrapper, QUERY.column("id"));
        if (query.getTermId() != null) {
            wrapper.eq(QUERY.column("termId"), query.getTermId());
        }
        if (query.getCourseId() != null) {
            wrapper.eq(QUERY.column("courseId"), query.getCourseId());
        }
        if (query.getClassTypeId() != null) {
            wrapper.eq(QUERY.column("classTypeId"), query.getClassTypeId());
        }
        if (query.getStatus() != null && !query.getStatus().isBlank()) {
            wrapper.eq(QUERY.column("status"), query.getStatus().trim());
        }
        // 关键字候选集由实体注解声明（班级编码/名称），客户端只能收窄
        QUERY.applyKeyword(wrapper, query.getKeyword(), query.getKeywordFields());
        // 最后一步：客户端 conditions + 排序 + 默认序（含主键兜底）
        QUERY.apply(wrapper, query);
        Page<TeachingClassEntity> page = teachingClassMapper.selectPage(
            new Page<>(query.getPage(), query.getPageSize()), wrapper);
        return PageResult.of(page, toPageViews(page.getRecords()));
    }

    /** 按当前页批量回带关联名称：一屏最多 1000 行，五次批量查询即可，不再逐行反查。 */
    private List<TeachingClassPageView> toPageViews(List<TeachingClassEntity> entities) {
        if (entities.isEmpty()) {
            return List.of();
        }
        Map<Long, CampusEntity> campusMap = loadByIds(distinctIds(entities,
                TeachingClassEntity::getCampusId), campusMapper, CampusEntity::getId);
        Map<Long, TermEntity> termMap = loadByIds(distinctIds(entities,
                TeachingClassEntity::getTermId), termMapper, TermEntity::getId);
        Map<Long, CourseEntity> courseMap = loadByIds(distinctIds(entities,
                TeachingClassEntity::getCourseId), courseMapper, CourseEntity::getId);
        Map<Long, ClassTypeEntity> classTypeMap = loadByIds(distinctIds(entities,
                TeachingClassEntity::getClassTypeId), classTypeMapper, ClassTypeEntity::getId);
        Map<Long, TeacherEntity> teacherMap = loadByIds(distinctIds(entities,
                TeachingClassEntity::getTeacherId), teacherMapper, TeacherEntity::getId);
        return entities.stream()
            .map(entity -> {
                CampusEntity campus = campusMap.get(entity.getCampusId());
                TermEntity term = termMap.get(entity.getTermId());
                CourseEntity course = courseMap.get(entity.getCourseId());
                ClassTypeEntity classType = classTypeMap.get(entity.getClassTypeId());
                TeacherEntity teacher = teacherMap.get(entity.getTeacherId());
                return new TeachingClassPageView(
                    entity.getId(),
                    entity.getInstitutionId(),
                    entity.getCampusId(),
                    campus == null ? null : campus.getCampusName(),
                    entity.getTermId(),
                    term == null ? null : term.getTermName(),
                    entity.getCourseId(),
                    course == null ? null : course.getCourseName(),
                    entity.getClassTypeId(),
                    classType == null ? null : classType.getTypeName(),
                    entity.getClassCode(),
                    entity.getClassName(),
                    entity.getTeacherId(),
                    teacher == null ? null : teacher.getTeacherName(),
                    entity.getCapacityLimit(),
                    entity.getCurrentStudents(),
                    entity.getWeeklyLessons(),
                    entity.getWeeklyLessonsMode(),
                    entity.getWeeklyLessonsInput(),
                    entity.getTotalLessons(),
                    entity.getStatus(),
                    entity.getOpenedAt(),
                    entity.getRemark()
                );
            })
            .toList();
    }

    /**
     * 按 id 批量取实体并建 id → 实体映射。
     * 空集合必须在这里短路：MyBatis-Plus 的 selectBatchIds 传空集合会拼出
     * {@code id IN ( )}，MySQL 直接报语法错误（不是"不查库返回空"）。
     * 返回 {@link Collections#emptyMap()} 而不是 {@code Map.of()}：外键可能为 null，
     * 不可变空 Map 的 get(null) 会抛 NPE，空 Map 必须允许 null 键查询。
     */
    private static <E> Map<Long, E> loadByIds(List<Long> ids, BaseMapper<E> mapper,
                                              Function<E, Long> idGetter) {
        if (ids.isEmpty()) {
            return Collections.emptyMap();
        }
        return mapper.selectBatchIds(ids).stream()
            .collect(Collectors.toMap(idGetter, Function.identity()));
    }

    /** 取当前页某外键列的非空去重值；空列表由 {@link #loadByIds} 短路，不会发出查询。 */
    private List<Long> distinctIds(List<TeachingClassEntity> entities,
                                   Function<TeachingClassEntity, Long> getter) {
        return entities.stream()
            .map(getter)
            .filter(Objects::nonNull)
            .distinct()
            .toList();
    }

    @Override
    public List<ClassOptionView> listClassOptions(Long institutionId, Long campusId, Long termId, String keyword,
                                                  List<Long> ids) {
        LambdaQueryWrapper<TeachingClassEntity> wrapper = new LambdaQueryWrapper<TeachingClassEntity>()
            .select(TeachingClassEntity::getId, TeachingClassEntity::getClassCode, TeachingClassEntity::getClassName,
                TeachingClassEntity::getCampusId, TeachingClassEntity::getTermId);
        applyScope(wrapper, institutionId, campusId, termId);
        List<Long> distinctIds = ids == null ? List.of()
            : ids.stream().filter(java.util.Objects::nonNull).distinct().toList();
        String trimmedKeyword = normalize(keyword);
        if (!distinctIds.isEmpty()) {
            // 按 id 回查用于给表格行补名称，关键字让位，否则传了 ids 也查不到
            wrapper.in(TeachingClassEntity::getId, distinctIds);
        } else if (trimmedKeyword != null && !trimmedKeyword.isEmpty()) {
            wrapper.and(w -> w
                .like(TeachingClassEntity::getClassName, trimmedKeyword)
                .or()
                .like(TeachingClassEntity::getClassCode, trimmedKeyword));
        }
        wrapper.orderByAsc(TeachingClassEntity::getCampusId).orderByAsc(TeachingClassEntity::getClassCode);
        wrapper.last("LIMIT " + (distinctIds.isEmpty() ? CLASS_OPTION_LIMIT : CLASS_LABEL_LIMIT));
        return teachingClassMapper.selectList(wrapper).stream()
            .map(item -> new ClassOptionView(item.getId(), item.getClassCode(), item.getClassName(),
                item.getCampusId(), item.getTermId()))
            .toList();
    }

    @Override
    public long countClasses(Long institutionId, Long campusId, Long termId) {
        LambdaQueryWrapper<TeachingClassEntity> wrapper = new LambdaQueryWrapper<>();
        applyScope(wrapper, institutionId, campusId, termId);
        Long count = teachingClassMapper.selectCount(wrapper);
        return count == null ? 0L : count;
    }

    @Override
    public TeachingClassEntity getClassDetail(Long id, Long institutionId) {
        TeachingClassEntity teachingClass = requireClass(id);
        InstitutionScopeGuard.assertOwn(teachingClass.getInstitutionId(), "班级");
        Long resolvedInstitutionId = InstitutionScopeGuard.resolveForQuery(
            institutionId, "班级");
        if (resolvedInstitutionId != null
            && !Objects.equals(teachingClass.getInstitutionId(), resolvedInstitutionId)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "班级不属于该机构：" + teachingClass.getClassCode());
        }
        CampusScopeGuard.assertCampus(teachingClass.getCampusId(), "班级");
        return teachingClass;
    }

    /** 班级查询的统一筛选口径：三个范围参数都是"传了才过滤"。 */
    private void applyScope(LambdaQueryWrapper<TeachingClassEntity> wrapper, Long institutionId, Long campusId, Long termId) {
        Long resolvedInstitutionId = InstitutionScopeGuard.resolveForQuery(institutionId, "班级");
        if (resolvedInstitutionId != null) {
            wrapper.eq(TeachingClassEntity::getInstitutionId, resolvedInstitutionId);
        }
        if (campusId != null) {
            CampusScopeGuard.assertCampus(campusId, "班级");
            wrapper.eq(TeachingClassEntity::getCampusId, campusId);
        }
        // 客户端 campusId 只是额外收窄；受限角色即使不传也要按白名单过滤
        CampusScopeGuard.apply(wrapper, TeachingClassEntity::getCampusId);
        ClassScopeGuard.apply(wrapper, TeachingClassEntity::getId);
        if (termId != null) {
            wrapper.eq(TeachingClassEntity::getTermId, termId);
        }
    }

    @Override
    @Transactional
    public TeachingClassEntity createClass(TeachingClassCreateRequest request) {
        InstitutionScopeGuard.assertOwn(request.institutionId(), "班级");
        CampusScopeGuard.assertCampus(request.campusId(), "班级");
        // 受限角色新建的班级不会自动进入自己的白名单，等于建完就看不见；直接拒绝更直观
        ClassScopeGuard.assertUnrestricted("新建班级");
        validateRequest(request);
        int capacityLimit = normalizeCapacityLimit(request.capacityLimit());
        String classCode = codeRuleService.resolveForCreate("class", request.classCode());
        String className = normalize(request.className());
        assertUniqueClassCode(request.campusId(), classCode, null);
        assertUniqueClassName(request.campusId(), className, null);

        TeachingClassEntity entity = new TeachingClassEntity();
        entity.setInstitutionId(request.institutionId());
        entity.setCampusId(request.campusId());
        entity.setTermId(request.termId());
        entity.setCourseId(request.courseId());
        entity.setClassTypeId(request.classTypeId());
        entity.setClassCode(classCode);
        entity.setClassName(className);
        entity.setTeacherId(request.teacherId());
        entity.setCapacityLimit(capacityLimit);
        applyLessonTarget(entity, request);
        entity.setCurrentStudents(0);
        entity.setStatus(normalizeStatus(request.status()));
        entity.setOpenedAt(request.openedAt());
        entity.setRemark(request.remark());
        entity.setDeleted(Boolean.FALSE);
        try {
            teachingClassMapper.insert(entity);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "该校区下班级编码或班级名称已存在：" + classCode);
        }
        // 主讲教师以班级教师关系为准：只写 jp_class.teacher_id 不建关系，班级详情页会提示"班级未设置主讲教师"
        classTeacherService.assignPrimaryTeacher(entity.getInstitutionId(), entity.getId(), request.teacherId());
        classChangeNoticeService.syncClassNotices(entity.getInstitutionId(), entity.getId());
        return entity;
    }

    @Override
    @Transactional
    public TeachingClassEntity updateClass(Long id, TeachingClassCreateRequest request) {
        TeachingClassEntity existing = requireClass(id);
        InstitutionScopeGuard.assertOwn(existing.getInstitutionId(), "班级");
        CampusScopeGuard.assertCampus(existing.getCampusId(), "班级");
        CampusScopeGuard.assertCampus(request.campusId(), "班级");
        validateRequest(request);
        if (!Objects.equals(existing.getInstitutionId(), request.institutionId())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "班级不属于该机构：" + existing.getClassCode());
        }
        int capacityLimit = normalizeCapacityLimit(request.capacityLimit());
        int activeStudents = countActiveStudents(id);
        if (activeStudents > capacityLimit) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "容量上限不能小于当前在班人数：" + activeStudents);
        }
        // 编辑是整表单覆盖，留空不能当成"再要一个新号"，只能报空（补号只在新增路径）
        String classCode = requireNonBlank(request.classCode(), "班级编码");
        String className = normalize(request.className());
        assertUniqueClassCode(request.campusId(), classCode, id);
        assertUniqueClassName(request.campusId(), className, id);

        existing.setInstitutionId(request.institutionId());
        existing.setCampusId(request.campusId());
        existing.setTermId(request.termId());
        existing.setCourseId(request.courseId());
        existing.setClassTypeId(request.classTypeId());
        existing.setClassCode(classCode);
        existing.setClassName(className);
        // 主讲教师不在这里直接改列，统一交给班级教师关系回写，避免两张表口径不一致
        existing.setCapacityLimit(capacityLimit);
        applyLessonTarget(existing, request);
        existing.setCurrentStudents(activeStudents);
        existing.setStatus(normalizeStatus(request.status()));
        existing.setOpenedAt(request.openedAt());
        existing.setRemark(request.remark());
        try {
            teachingClassMapper.updateById(existing);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "该校区下班级编码或班级名称已存在：" + classCode);
        }
        classTeacherService.assignPrimaryTeacher(existing.getInstitutionId(), existing.getId(), request.teacherId());
        existing.setTeacherId(request.teacherId());
        classChangeNoticeService.syncClassNotices(existing.getInstitutionId(), existing.getId());
        return existing;
    }

    @Override
    @Transactional
    public void deleteClass(Long id) {
        TeachingClassEntity existing = requireClass(id);
        InstitutionScopeGuard.assertOwn(existing.getInstitutionId(), "班级");
        CampusScopeGuard.assertCampus(existing.getCampusId(), "班级");
        Long activeStudents = classStudentMapper.selectCount(new LambdaQueryWrapper<ClassStudentEntity>()
            .eq(ClassStudentEntity::getClassId, id)
            .eq(ClassStudentEntity::getStatus, "active"));
        if (activeStudents != null && activeStudents > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "班级仍有在读学员：" + existing.getClassCode() + "，请先移出班级学员");
        }
        // 被角色数据范围引用的班级不能删：删掉后授权行只剩一个查不到的 ID，角色会静默少看一个班
        if (roleDataScopeMapper != null) {
            Long refs = roleDataScopeMapper.selectCount(new LambdaQueryWrapper<RoleDataScopeEntity>()
                .eq(RoleDataScopeEntity::getInstitutionId, existing.getInstitutionId())
                .eq(RoleDataScopeEntity::getScopeType, ClassScopeGuard.DIMENSION_KEY)
                .eq(RoleDataScopeEntity::getScopeValue, id));
            if (refs != null && refs > 0) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "该班级仍被 " + refs + " 个角色数据范围引用，请先在角色数据范围里移除后再删除");
            }
        }
        teachingClassMapper.deleteById(id);
    }

    private void validateRequest(TeachingClassCreateRequest request) {
        requireInstitution(request.institutionId());
        requireCampusInInstitution(request.campusId(), request.institutionId());
        if (request.termId() != null) {
            requireTermInInstitution(request.termId(), request.institutionId());
        }
        if (request.courseId() != null) {
            requireCourseInInstitution(request.courseId(), request.institutionId());
        }
        if (request.classTypeId() != null) {
            requireClassTypeInInstitution(request.classTypeId(), request.institutionId());
        }
        if (request.teacherId() != null) {
            requireTeacherInInstitution(request.teacherId(), request.institutionId());
        }
    }

    private void requireInstitution(Long institutionId) {
        if (institutionMapper.selectById(institutionId) == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "机构不存在：" + institutionId);
        }
    }

    private void requireCampusInInstitution(Long campusId, Long institutionId) {
        CampusEntity campus = campusMapper.selectById(campusId);
        if (campus == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "校区不存在：" + campusId);
        }
        if (!Objects.equals(campus.getInstitutionId(), institutionId)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "校区不属于该机构：" + campus.getCampusCode());
        }
    }

    private void requireTermInInstitution(Long termId, Long institutionId) {
        TermEntity term = termMapper.selectById(termId);
        if (term == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "学期不存在：" + termId);
        }
        if (!Objects.equals(term.getInstitutionId(), institutionId)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "学期不属于该机构：" + term.getTermCode());
        }
    }

    private void requireTeacherInInstitution(Long teacherId, Long institutionId) {
        TeacherEntity teacher = teacherMapper.selectById(teacherId);
        if (teacher == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "教师不存在：" + teacherId);
        }
        if (!Objects.equals(teacher.getInstitutionId(), institutionId)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "教师不属于该机构：" + teacher.getTeacherCode());
        }
    }

    private void requireCourseInInstitution(Long courseId, Long institutionId) {
        CourseEntity course = courseMapper.selectById(courseId);
        if (course == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "课程不存在：" + courseId);
        }
        if (!Objects.equals(course.getInstitutionId(), institutionId)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "课程不属于该机构：" + course.getCourseCode());
        }
    }

    private void requireClassTypeInInstitution(Long classTypeId, Long institutionId) {
        ClassTypeEntity classType = classTypeMapper.selectById(classTypeId);
        if (classType == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "班型不存在：" + classTypeId);
        }
        if (!Objects.equals(classType.getInstitutionId(), institutionId)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "班型不属于该机构：" + classType.getTypeCode());
        }
    }

    private void assertUniqueClassCode(Long campusId, String classCode, Long excludeId) {
        LambdaQueryWrapper<TeachingClassEntity> wrapper = new LambdaQueryWrapper<TeachingClassEntity>()
            .eq(TeachingClassEntity::getCampusId, campusId)
            .eq(TeachingClassEntity::getClassCode, classCode);
        if (excludeId != null) {
            wrapper.ne(TeachingClassEntity::getId, excludeId);
        }
        Long count = teachingClassMapper.selectCount(wrapper);
        if (count != null && count > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "该校区下班级编码已存在：" + classCode);
        }
    }

    private void assertUniqueClassName(Long campusId, String className, Long excludeId) {
        LambdaQueryWrapper<TeachingClassEntity> wrapper = new LambdaQueryWrapper<TeachingClassEntity>()
            .eq(TeachingClassEntity::getCampusId, campusId)
            .eq(TeachingClassEntity::getClassName, className);
        if (excludeId != null) {
            wrapper.ne(TeachingClassEntity::getId, excludeId);
        }
        Long count = teachingClassMapper.selectCount(wrapper);
        if (count != null && count > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "该校区下班级名称已存在：" + className);
        }
    }

    private TeachingClassEntity requireClass(Long id) {
        TeachingClassEntity teachingClass = teachingClassMapper.selectById(id);
        if (teachingClass == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "班级不存在：" + id);
        }
        ClassScopeGuard.assertClass(teachingClass.getId(), "班级");
        return teachingClass;
    }

    private int normalizeCapacityLimit(Integer capacityLimit) {
        return capacityLimit == null ? 0 : capacityLimit;
    }

    /**
     * 写入课时目标三列：口径与原值照用户填的存，{@code weekly_lessons} 一律由换算器得出。
     *
     * <p>请求里的 {@code weeklyLessons} 只在"没传原值"时充当原值，让只发这一个字段的旧调用方
     * 行为不变；口径为 monthly 时以原值换算为准，直发的 {@code weeklyLessons} 不生效。</p>
     */
    private void applyLessonTarget(TeachingClassEntity entity, TeachingClassCreateRequest request) {
        String mode = LessonTargetConverter.normalizeMode(request.weeklyLessonsMode());
        Integer input = request.weeklyLessonsInput() != null ? request.weeklyLessonsInput() : request.weeklyLessons();
        entity.setWeeklyLessonsMode(mode);
        entity.setWeeklyLessonsInput(input);
        entity.setWeeklyLessons(LessonTargetConverter.toWeekly(mode, input));
        entity.setTotalLessons(request.totalLessons());
    }

    private int countActiveStudents(Long classId) {
        Long count = classStudentMapper.selectCount(new LambdaQueryWrapper<ClassStudentEntity>()
            .eq(ClassStudentEntity::getClassId, classId)
            .eq(ClassStudentEntity::getStatus, "active"));
        return count == null ? 0 : count.intValue();
    }

    private String normalizeStatus(String status) {
        return status == null || status.isBlank() ? "planning" : status.trim();
    }

    private String normalize(String value) {
        return value == null ? null : value.trim();
    }

    private String requireNonBlank(String value, String label) {
        if (value == null || value.isBlank()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, label + "不能为空");
        }
        return value.trim();
    }
}
