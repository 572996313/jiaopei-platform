package com.cornerstone.module.organization;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cornerstone.core.auth.aspect.PermissionGuardAspect;
import com.cornerstone.core.auth.security.RestAccessDeniedHandler;
import com.cornerstone.core.auth.security.RestAuthenticationEntryPoint;
import com.cornerstone.core.auth.security.StubAuthenticationFilter;
import com.cornerstone.core.auth.service.PermissionService;
import com.cornerstone.core.common.model.ConditionQuery;
import com.cornerstone.core.common.web.ApiResponseAdvice;
import com.cornerstone.core.common.web.GlobalExceptionHandler;
import com.cornerstone.core.common.web.TraceIdFilter;
import com.cornerstone.core.config.SecurityConfig;
import com.cornerstone.module.education.course.controller.ClassTypeController;
import com.cornerstone.module.education.course.controller.CourseCategoryController;
import com.cornerstone.module.education.course.controller.CourseController;
import com.cornerstone.module.education.course.dto.ClassTypeCreateRequest;
import com.cornerstone.module.education.course.dto.ClassTypeUpdateRequest;
import com.cornerstone.module.education.course.dto.CourseCategoryCreateRequest;
import com.cornerstone.module.education.course.dto.CourseCategoryUpdateRequest;
import com.cornerstone.module.education.course.dto.CourseCreateRequest;
import com.cornerstone.module.education.course.dto.CourseUpdateRequest;
import com.cornerstone.module.education.course.service.ClassTypeService;
import com.cornerstone.module.education.course.service.CourseCategoryService;
import com.cornerstone.module.education.course.service.CourseService;
import com.cornerstone.module.education.domain.entity.ClassTeacherEntity;
import com.cornerstone.module.education.domain.entity.ClassTypeEntity;
import com.cornerstone.module.education.domain.entity.CourseCategoryEntity;
import com.cornerstone.module.education.domain.entity.CourseEntity;
import com.cornerstone.module.education.domain.entity.StudentParentEntity;
import com.cornerstone.module.education.domain.entity.TeacherEntity;
import com.cornerstone.module.education.domain.entity.TeachingClassEntity;
import com.cornerstone.module.education.student.controller.StudentController;
import com.cornerstone.module.education.student.controller.StudentParentController;
import com.cornerstone.module.education.student.dto.StudentParentCreateRequest;
import com.cornerstone.module.education.student.service.StudentParentService;
import com.cornerstone.module.education.student.service.StudentService;
import com.cornerstone.module.education.teacher.controller.TeacherController;
import com.cornerstone.module.education.teacher.dto.TeacherCreateRequest;
import com.cornerstone.module.education.teacher.dto.TeacherUpdateRequest;
import com.cornerstone.module.education.teacher.service.TeacherAccountLinkService;
import com.cornerstone.module.education.teacher.service.TeacherService;
import com.cornerstone.module.education.teachingclass.controller.ClassChangeNoticeController;
import com.cornerstone.module.education.teachingclass.controller.ClassTeacherController;
import com.cornerstone.module.education.teachingclass.controller.TeachingClassController;
import com.cornerstone.module.education.teachingclass.dto.ClassTeacherCreateRequest;
import com.cornerstone.module.education.teachingclass.dto.TeachingClassCreateRequest;import com.cornerstone.module.education.teachingclass.service.ClassTeacherService;
import com.cornerstone.module.education.teachingclass.service.ClassChangeNoticeService;
import com.cornerstone.module.education.teachingclass.service.TeachingClassService;
import com.cornerstone.module.organization.controller.ClassroomController;
import com.cornerstone.module.organization.controller.TermController;
import com.cornerstone.module.organization.controller.TimeSlotController;
import com.cornerstone.module.organization.domain.entity.ClassroomEntity;
import com.cornerstone.module.organization.domain.entity.TermEntity;
import com.cornerstone.module.organization.domain.entity.TimeSlotEntity;
import com.cornerstone.module.organization.dto.ClassroomCreateRequest;
import com.cornerstone.module.organization.dto.ClassroomUpdateRequest;
import com.cornerstone.module.organization.dto.TermCreateRequest;
import com.cornerstone.module.organization.dto.TermUpdateRequest;
import com.cornerstone.module.organization.dto.TimeSlotCreateRequest;
import com.cornerstone.module.organization.dto.TimeSlotPageQuery;
import com.cornerstone.module.organization.dto.TimeSlotUpdateRequest;
import com.cornerstone.module.organization.service.ClassroomService;
import com.cornerstone.module.organization.service.TermService;
import com.cornerstone.module.organization.service.TimeSlotService;
import com.cornerstone.support.WebMvcSecurityTestConfig;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = {
    ClassroomController.class,
    TermController.class,
    TimeSlotController.class,
    TeacherController.class,
    StudentController.class,
    TeachingClassController.class,
    CourseCategoryController.class,
    CourseController.class,
    ClassTypeController.class,
    ClassTeacherController.class,
    ClassChangeNoticeController.class,
    StudentParentController.class
})
@Import({
    // 业务模块改由 AutoConfiguration 装配，@WebMvcTest 切片会关掉自动配置，
    // 所以下面这些业务控制器必须在切片里显式 @Import，否则接口 404。
    ClassroomController.class,
    TermController.class,
    TimeSlotController.class,
    TeacherController.class,
    StudentController.class,
    TeachingClassController.class,
    CourseCategoryController.class,
    CourseController.class,
    ClassTypeController.class,
    ClassTeacherController.class,
    ClassChangeNoticeController.class,
    StudentParentController.class,
    SecurityConfig.class,
    RestAuthenticationEntryPoint.class,
    RestAccessDeniedHandler.class,
    StubAuthenticationFilter.class,
    TraceIdFilter.class,
    ApiResponseAdvice.class,
    GlobalExceptionHandler.class,
    PermissionGuardAspect.class,
    WebMvcSecurityTestConfig.class
})
class SecondThirdMainlineApiCompatibilityWebTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ClassroomService classroomService;

    @MockBean
    private TermService termService;

    @MockBean
    private TimeSlotService timeSlotService;

    @MockBean
    private TeacherService teacherService;

    @MockBean
    private TeacherAccountLinkService teacherAccountLinkService;

    @MockBean
    private StudentService studentService;

    @MockBean
    private TeachingClassService teachingClassService;

    @MockBean
    private CourseCategoryService courseCategoryService;

    @MockBean
    private CourseService courseService;

    @MockBean
    private ClassTypeService classTypeService;

    @MockBean
    private ClassTeacherService classTeacherService;

    @MockBean
    private ClassChangeNoticeService classChangeNoticeService;

    @MockBean
    private StudentParentService studentParentService;

    @MockBean
    private PermissionService permissionService;

    @BeforeEach
    void allowStubUser() {
        given(permissionService.hasPermission(any(), anyString())).willReturn(true);
        given(classroomService.listClassrooms(any(), any(), any())).willReturn(List.of());
        given(termService.listTerms(any(), any())).willReturn(List.of());
        given(timeSlotService.listTimeSlots(any(), any(), any(), any())).willReturn(List.of());
        given(timeSlotService.pageTimeSlots(any(), any())).willReturn(
            new com.cornerstone.core.common.api.PageResult<>(List.of(), 0, 1, 20));
        given(teacherService.listTeachers(any(), any())).willReturn(List.of());
        given(studentService.listStudents(any(), any())).willReturn(List.of());
        given(teachingClassService.listClasses(any(), any(), any())).willReturn(List.of());
        given(courseCategoryService.listCategories(any())).willReturn(List.of());
        given(courseService.listCourses(any(), any())).willReturn(List.of());
        given(classTypeService.listClassTypes(any(), any())).willReturn(List.of());
        given(classTeacherService.listClassTeachers(any(), any())).willReturn(List.of());
        given(classChangeNoticeService.listNotices(any(), any(), any())).willReturn(List.of());
        given(studentParentService.listStudentParents(any(), any())).willReturn(List.of());
    }

    @Test
    void secondMainlineListEndpointsAcceptBusinessStyleIds() throws Exception {
        mockMvc.perform(get("/api/organizations/classrooms")
                .param("campusId", "CMP-001")
                .header("Authorization", "Bearer stub-access-token"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true));
        // 机构一律取登录态（第一个 1L），不接受请求参数：教室表没有机构列，服务端按本校区的 id 集合收窄
        verify(classroomService).listClassrooms(eq(1L), eq(1L), any(ConditionQuery.class));

        mockMvc.perform(get("/api/organizations/terms")
                .param("institutionId", "INST-001")
                .header("Authorization", "Bearer stub-access-token"))
            .andExpect(status().isOk());
        verify(termService).listTerms(eq(1L), any(ConditionQuery.class));

        mockMvc.perform(get("/api/organizations/time-slots")
                .param("institutionId", "INST-001")
                .header("Authorization", "Bearer stub-access-token"))
            .andExpect(status().isOk());
        verify(timeSlotService).listTimeSlots(1L, 1L, null, null);

        mockMvc.perform(get("/api/organizations/time-slots")
                .param("campusId", "CMP-002")
                .header("Authorization", "Bearer stub-access-token"))
            .andExpect(status().isOk());
        verify(timeSlotService).listTimeSlots(1L, null, 2L, null);
    }

    /** 查询区筛选走通用 conditions 协议：原样透传给服务层，机构/校区仍按登录态与入参解析 */
    @Test
    void timeSlotListPassesQueryFilters() throws Exception {
        String conditions = "[{\"field\":\"templateId\",\"op\":\"isNull\"},"
            + "{\"field\":\"weekday\",\"op\":\"eq\",\"value\":\"3\"}]";
        mockMvc.perform(get("/api/organizations/time-slots")
                .param("conditions", conditions)
                .header("Authorization", "Bearer stub-access-token"))
            .andExpect(status().isOk());
        verify(timeSlotService).listTimeSlots(1L, null, null, conditions);
    }

    /** 全量数组接口同样接收服务端排序参数：单列 sortField/sortOrder 与多列 sorts 都透传到服务层 */
    @Test
    void fullListEndpointsPassSortParamsToService() throws Exception {
        mockMvc.perform(get("/api/organizations/classrooms")
                .param("sortField", "classroomName")
                .param("sortOrder", "desc")
                .header("Authorization", "Bearer stub-access-token"))
            .andExpect(status().isOk());
        ArgumentCaptor<ConditionQuery> classroomQuery = ArgumentCaptor.forClass(ConditionQuery.class);
        verify(classroomService).listClassrooms(eq(1L), any(), classroomQuery.capture());
        assertEquals("classroomName", classroomQuery.getValue().getSortField());
        assertEquals("desc", classroomQuery.getValue().getSortOrder());

        String sorts = "[{\"field\":\"startDate\",\"order\":\"asc\"}]";
        mockMvc.perform(get("/api/organizations/terms")
                .param("institutionId", "INST-001")
                .param("sorts", sorts)
                .header("Authorization", "Bearer stub-access-token"))
            .andExpect(status().isOk());
        ArgumentCaptor<ConditionQuery> termQuery = ArgumentCaptor.forClass(ConditionQuery.class);
        verify(termService).listTerms(eq(1L), termQuery.capture());
        assertEquals(sorts, termQuery.getValue().getSorts());
    }

    /** 列表页改分页后：/page 接分页参数与同一套 conditions，机构/校区仍走范围参数 */
    @Test
    void timeSlotPageAcceptsPagingAndConditions() throws Exception {
        String conditions = """
            [{"field":"weekday","op":"eq","value":"3"},
             {"field":"status","op":"eq","value":"active"}]
            """;

        mockMvc.perform(get("/api/organizations/time-slots/page")
                .param("page", "2")
                .param("pageSize", "20")
                .param("institutionId", "1")
                .param("campusId", "2")
                .param("sortField", "startTime")
                .param("sortOrder", "desc")
                .param("conditions", conditions)
                .header("Authorization", "Bearer stub-access-token"))
            .andExpect(status().isOk());

        ArgumentCaptor<TimeSlotPageQuery> captor = ArgumentCaptor.forClass(TimeSlotPageQuery.class);
        verify(timeSlotService).pageTimeSlots(eq(1L), captor.capture());
        TimeSlotPageQuery query = captor.getValue();
        assertEquals(2, query.getPage());
        assertEquals(20, query.getPageSize());
        assertEquals(1L, query.getInstitutionId());
        assertEquals(2L, query.getCampusId());
        assertEquals("startTime", query.getSortField());
        assertEquals("desc", query.getSortOrder());
        assertEquals(conditions, query.getConditions());
    }

    @Test
    void thirdMainlineListEndpointsAcceptBusinessStyleIds() throws Exception {
        mockMvc.perform(get("/api/education/teachers")
                .param("institutionId", "INST-001")
                .param("campusId", "CMP-001")
                .header("Authorization", "Bearer stub-access-token"))
            .andExpect(status().isOk());
        verify(teacherService).listTeachers(1L, 1L);

        mockMvc.perform(get("/api/education/students")
                .param("institutionId", "INST-001")
                .header("Authorization", "Bearer stub-access-token"))
            .andExpect(status().isOk());
        verify(studentService).listStudents(1L, null);

        mockMvc.perform(get("/api/education/classes")
                .param("institutionId", "INST-001")
                .param("campusId", "CMP-001")
                .param("termId", "TERM-001")
                .header("Authorization", "Bearer stub-access-token"))
            .andExpect(status().isOk());
        verify(teachingClassService).listClasses(1L, 1L, 1L);

        mockMvc.perform(get("/api/education/course-categories")
                .param("institutionId", "INST-001")
                .header("Authorization", "Bearer stub-access-token"))
            .andExpect(status().isOk());
        verify(courseCategoryService).listCategories(1L);

        mockMvc.perform(get("/api/education/courses")
                .param("institutionId", "INST-001")
                .param("categoryId", "CAT-001")
                .header("Authorization", "Bearer stub-access-token"))
            .andExpect(status().isOk());
        verify(courseService).listCourses(1L, 1L);

        mockMvc.perform(get("/api/education/class-types")
                .param("institutionId", "INST-001")
                .header("Authorization", "Bearer stub-access-token"))
            .andExpect(status().isOk());
        verify(classTypeService).listClassTypes(eq(1L), any(ConditionQuery.class));

        mockMvc.perform(get("/api/education/class-teachers")
                .param("classId", "CLS-001")
                .param("teacherId", "TCH-001")
                .header("Authorization", "Bearer stub-access-token"))
            .andExpect(status().isOk());
        verify(classTeacherService).listClassTeachers(1L, 1L);

        mockMvc.perform(get("/api/education/student-parents")
                .param("institutionId", "INST-001")
                .param("studentId", "ST-001")
                .header("Authorization", "Bearer stub-access-token"))
            .andExpect(status().isOk());
        verify(studentParentService).listStudentParents(1L, 1L);

        mockMvc.perform(get("/api/education/class-change-notices")
                .param("institutionId", "INST-001")
                .param("classId", "CLS-001")
                .param("noticeStatus", "pending")
                .header("Authorization", "Bearer stub-access-token"))
            .andExpect(status().isOk());
        verify(classChangeNoticeService).listNotices(1L, 1L, "pending");
    }

    @Test
    void createTeacherAcceptsSnakeCaseFrontendPayload() throws Exception {
        given(teacherService.createTeacher(any())).willAnswer(invocation -> {
            TeacherCreateRequest request = invocation.getArgument(0);
            TeacherEntity entity = new TeacherEntity();
            entity.setId(100L);
            entity.setInstitutionId(request.institutionId());
            entity.setCampusId(request.campusId());
            entity.setTeacherCode(request.teacherCode());
            entity.setTeacherName(request.teacherName());
            entity.setPhone(request.phone());
            return entity;
        });

        mockMvc.perform(post("/api/education/teachers")
                .header("Authorization", "Bearer stub-access-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "institution_id": "INST-001",
                      "campus_id": "CMP-001",
                      "teacher_code": "TC-009",
                      "teacher_name": "王老师",
                      "mobile": "13800000009",
                      "employment_type": "全职",
                      "status": "active"
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.institutionId").value(1))
            .andExpect(jsonPath("$.data.campusId").value(1))
            .andExpect(jsonPath("$.data.phone").value("13800000009"));
    }

    @Test
    void updateTeacherAcceptsSnakeCaseFrontendPayload() throws Exception {
        given(teacherService.updateTeacher(any(), any())).willAnswer(invocation -> {
            Long id = invocation.getArgument(0);
            TeacherUpdateRequest request = invocation.getArgument(1);
            TeacherEntity entity = new TeacherEntity();
            entity.setId(id);
            entity.setInstitutionId(1L);
            entity.setCampusId(request.campusId());
            entity.setTeacherCode(request.teacherCode());
            entity.setTeacherName(request.teacherName());
            entity.setPhone(request.phone());
            return entity;
        });

        mockMvc.perform(put("/api/education/teachers/401")
                .header("Authorization", "Bearer stub-access-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "campus_id": "CMP-001",
                      "teacher_code": "TC-010",
                      "teacher_name": "李老师",
                      "mobile": "13800000010",
                      "employment_type": "兼职",
                      "status": "active"
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(401))
            .andExpect(jsonPath("$.data.campusId").value(1))
            .andExpect(jsonPath("$.data.phone").value("13800000010"));
        verify(teacherService).updateTeacher(eq(401L), any());
    }

    @Test
    void deleteTeacherDeletesById() throws Exception {
        mockMvc.perform(delete("/api/education/teachers/401")
                .header("Authorization", "Bearer stub-access-token"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.message").value("教师已删除"));
        verify(teacherService).deleteTeacher(401L);
    }

    @Test
    void updateOrganizationResourcesAcceptSnakeCasePayload() throws Exception {
        given(classroomService.updateClassroom(any(), any())).willAnswer(invocation -> {
            Long id = invocation.getArgument(0);
            ClassroomUpdateRequest request = invocation.getArgument(1);
            ClassroomEntity entity = new ClassroomEntity();
            entity.setId(id);
            entity.setCampusId(request.campusId() == null ? 1L : request.campusId());
            entity.setClassroomCode(request.classroomCode());
            entity.setClassroomName(request.classroomName());
            entity.setSeatCapacity(request.seatCapacity());
            entity.setStatus(request.status());
            return entity;
        });
        given(termService.updateTerm(any(), any())).willAnswer(invocation -> {
            Long id = invocation.getArgument(0);
            TermUpdateRequest request = invocation.getArgument(1);
            TermEntity entity = new TermEntity();
            entity.setId(id);
            entity.setInstitutionId(1L);
            entity.setTermCode(request.termCode());
            entity.setTermName(request.termName());
            entity.setAcademicYear(request.academicYear());
            entity.setStartDate(request.startDate());
            entity.setEndDate(request.endDate());
            entity.setStatus(request.status());
            return entity;
        });
        given(timeSlotService.updateTimeSlot(any(), any(), any())).willAnswer(invocation -> {
            Long id = invocation.getArgument(1);
            TimeSlotUpdateRequest request = invocation.getArgument(2);
            TimeSlotEntity entity = new TimeSlotEntity();
            entity.setId(id);
            entity.setInstitutionId(1L);
            entity.setCampusId(request.campusId());
            entity.setSlotCode(request.slotCode());
            entity.setSlotName(request.slotName());
            entity.setWeekday(request.weekday());
            entity.setStartTime(request.startTime());
            entity.setEndTime(request.endTime());
            entity.setDurationMinutes(request.durationMinutes());
            return entity;
        });

        mockMvc.perform(put("/api/organizations/classrooms/705")
                .header("Authorization", "Bearer stub-access-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "classroom_code": "ROOM-010",
                      "classroom_name": "十号教室",
                      "seat_capacity": 30,
                      "status": "disabled"
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(705))
            .andExpect(jsonPath("$.data.classroomCode").value("ROOM-010"))
            .andExpect(jsonPath("$.data.seatCapacity").value(30));
        verify(classroomService).updateClassroom(eq(705L), any());

        mockMvc.perform(put("/api/organizations/terms/706")
                .header("Authorization", "Bearer stub-access-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "term_code": "TERM-2026A",
                      "term_name": "2026 春季班",
                      "academic_year": "2026-2027",
                      "start_date": "2026-03-01",
                      "end_date": "2026-07-01",
                      "status": "active"
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(706))
            .andExpect(jsonPath("$.data.termCode").value("TERM-2026A"));
        verify(termService).updateTerm(eq(706L), any());

        mockMvc.perform(put("/api/organizations/time-slots/707")
                .header("Authorization", "Bearer stub-access-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "slot_code": "SAT-1",
                      "slot_name": "周六上午一节",
                      "weekday": 6,
                      "start_time": "08:00:00",
                      "end_time": "09:30:00",
                      "duration_minutes": 90
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(707))
            .andExpect(jsonPath("$.data.slotCode").value("SAT-1"))
            .andExpect(jsonPath("$.data.durationMinutes").value(90));
        verify(timeSlotService).updateTimeSlot(eq(1L), eq(707L), any());
    }

    @Test
    void updateCourseCategoryAndCourseAndClassTypeAcceptSnakeCasePayload() throws Exception {
        given(courseCategoryService.updateCategory(any(), any())).willAnswer(invocation -> {
            Long id = invocation.getArgument(0);
            CourseCategoryUpdateRequest request = invocation.getArgument(1);
            CourseCategoryEntity entity = new CourseCategoryEntity();
            entity.setId(id);
            entity.setInstitutionId(1L);
            entity.setCategoryCode(request.categoryCode());
            entity.setCategoryName(request.categoryName());
            entity.setSortOrder(request.sortOrder());
            return entity;
        });
        given(courseService.updateCourse(any(), any())).willAnswer(invocation -> {
            Long id = invocation.getArgument(0);
            CourseUpdateRequest request = invocation.getArgument(1);
            CourseEntity entity = new CourseEntity();
            entity.setId(id);
            entity.setInstitutionId(1L);
            entity.setCategoryId(request.categoryId());
            entity.setCourseCode(request.courseCode());
            entity.setCourseName(request.courseName());
            return entity;
        });
        given(classTypeService.updateClassType(any(), any())).willAnswer(invocation -> {
            Long id = invocation.getArgument(0);
            ClassTypeUpdateRequest request = invocation.getArgument(1);
            ClassTypeEntity entity = new ClassTypeEntity();
            entity.setId(id);
            entity.setInstitutionId(1L);
            entity.setTypeCode(request.typeCode());
            entity.setTypeName(request.typeName());
            entity.setMinStudents(request.minStudents());
            entity.setMaxStudents(request.maxStudents());
            return entity;
        });

        mockMvc.perform(put("/api/education/course-categories/801")
                .header("Authorization", "Bearer stub-access-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "category_code": "CAT-002",
                      "category_name": "美术",
                      "sort_order": 6
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(801))
            .andExpect(jsonPath("$.data.categoryCode").value("CAT-002"))
            .andExpect(jsonPath("$.data.sortOrder").value(6));
        verify(courseCategoryService).updateCategory(eq(801L), any());

        mockMvc.perform(put("/api/education/courses/802")
                .header("Authorization", "Bearer stub-access-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "course_code": "COURSE-002",
                      "course_name": "素描基础",
                      "subject_name": "美术"
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(802))
            .andExpect(jsonPath("$.data.courseCode").value("COURSE-002"));
        verify(courseService).updateCourse(eq(802L), any());

        mockMvc.perform(put("/api/education/class-types/803")
                .header("Authorization", "Bearer stub-access-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "type_code": "ONE_TO_TWO",
                      "type_name": "1对2",
                      "min_students": 2,
                      "max_students": 6
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(803))
            .andExpect(jsonPath("$.data.typeCode").value("ONE_TO_TWO"))
            .andExpect(jsonPath("$.data.maxStudents").value(6));
        verify(classTypeService).updateClassType(eq(803L), any());
    }

    @Test
    void deleteOrganizationResourceAndEducationArchiveDeletesById() throws Exception {
        mockMvc.perform(delete("/api/organizations/classrooms/701")
                .header("Authorization", "Bearer stub-access-token"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.message").value("教室已删除"));
        verify(classroomService).deleteClassroom(701L);

        mockMvc.perform(delete("/api/organizations/terms/702")
                .header("Authorization", "Bearer stub-access-token"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.message").value("学期已删除"));
        verify(termService).deleteTerm(702L);

        mockMvc.perform(delete("/api/organizations/time-slots/703")
                .header("Authorization", "Bearer stub-access-token"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.message").value("时间段已删除"));
        verify(timeSlotService).deleteTimeSlot(1L, 703L);

        mockMvc.perform(delete("/api/education/course-categories/805")
                .header("Authorization", "Bearer stub-access-token"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.message").value("课程分类已删除"));
        verify(courseCategoryService).deleteCategory(805L);

        mockMvc.perform(delete("/api/education/courses/806")
                .header("Authorization", "Bearer stub-access-token"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.message").value("课程已删除"));
        verify(courseService).deleteCourse(806L);

        mockMvc.perform(delete("/api/education/class-types/807")
                .header("Authorization", "Bearer stub-access-token"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.message").value("班型已删除"));
        verify(classTypeService).deleteClassType(807L);
    }

    @Test
    void deleteClassDeletesById() throws Exception {
        mockMvc.perform(delete("/api/education/classes/210")
                .header("Authorization", "Bearer stub-access-token"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.message").value("班级已删除"));
        verify(teachingClassService).deleteClass(210L);
    }

    @Test
    void createClassAcceptsSnakeCasePayloadWithoutCapacityLimit() throws Exception {
        given(teachingClassService.createClass(any())).willAnswer(invocation -> {
            TeachingClassCreateRequest request = invocation.getArgument(0);
            TeachingClassEntity entity = new TeachingClassEntity();
            entity.setId(200L);
            entity.setInstitutionId(request.institutionId());
            entity.setCampusId(request.campusId());
            entity.setTermId(request.termId());
            entity.setCourseId(request.courseId());
            entity.setClassTypeId(request.classTypeId());
            entity.setClassCode(request.classCode());
            entity.setClassName(request.className());
            entity.setCapacityLimit(request.capacityLimit() == null ? 0 : request.capacityLimit());
            return entity;
        });

        mockMvc.perform(post("/api/education/classes")
                .header("Authorization", "Bearer stub-access-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "institution_id": "INST-001",
                      "campus_id": "CMP-001",
                      "term_id": "TERM-001",
                      "course_id": "COURSE-001",
                      "class_type_id": "TYPE-001",
                      "class_code": "CL-009",
                      "class_name": "数学提升 B 班",
                      "status": "draft"
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.institutionId").value(1))
            .andExpect(jsonPath("$.data.campusId").value(1))
            .andExpect(jsonPath("$.data.termId").value(1))
            .andExpect(jsonPath("$.data.courseId").value(1))
            .andExpect(jsonPath("$.data.classTypeId").value(1))
            .andExpect(jsonPath("$.data.capacityLimit").value(0));
    }

    @Test
    void updateClassAcceptsSnakeCasePayload() throws Exception {
        given(teachingClassService.updateClass(any(), any())).willAnswer(invocation -> {
            Long id = invocation.getArgument(0);
            TeachingClassCreateRequest request = invocation.getArgument(1);
            TeachingClassEntity entity = new TeachingClassEntity();
            entity.setId(id);
            entity.setInstitutionId(request.institutionId());
            entity.setCampusId(request.campusId());
            entity.setTermId(request.termId());
            entity.setCourseId(request.courseId());
            entity.setClassTypeId(request.classTypeId());
            entity.setClassCode(request.classCode());
            entity.setClassName(request.className());
            entity.setTeacherId(request.teacherId());
            entity.setCapacityLimit(request.capacityLimit());
            entity.setCurrentStudents(request.currentStudents());
            entity.setStatus(request.status());
            entity.setRemark(request.remark());
            return entity;
        });

        mockMvc.perform(put("/api/education/classes/200")
                .header("Authorization", "Bearer stub-access-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "institution_id": "INST-001",
                      "campus_id": "CMP-001",
                      "term_id": "TERM-001",
                      "course_id": "COURSE-002",
                      "class_type_id": "TYPE-002",
                      "class_code": "CL-009",
                      "class_name": "数学提升 B 班",
                      "teacher_id": "TCH-001",
                      "capacity_limit": 24,
                      "current_students": 18,
                      "status": "active",
                      "remark": "切到正式维护接口"
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(200))
            .andExpect(jsonPath("$.data.courseId").value(2))
            .andExpect(jsonPath("$.data.classTypeId").value(2))
            .andExpect(jsonPath("$.data.teacherId").value(1))
            .andExpect(jsonPath("$.data.capacityLimit").value(24))
            .andExpect(jsonPath("$.data.currentStudents").value(18))
            .andExpect(jsonPath("$.data.status").value("active"))
            .andExpect(jsonPath("$.data.remark").value("切到正式维护接口"));
    }

    @Test
    void createCourseCategoryAndCourseAndClassTypeAcceptSnakeCasePayload() throws Exception {
        given(courseCategoryService.createCategory(any())).willAnswer(invocation -> {
            CourseCategoryCreateRequest request = invocation.getArgument(0);
            CourseCategoryEntity entity = new CourseCategoryEntity();
            entity.setId(301L);
            entity.setInstitutionId(request.institutionId());
            entity.setCategoryCode(request.categoryCode());
            entity.setCategoryName(request.categoryName());
            entity.setSortOrder(request.sortOrder());
            return entity;
        });
        given(courseService.createCourse(any())).willAnswer(invocation -> {
            CourseCreateRequest request = invocation.getArgument(0);
            CourseEntity entity = new CourseEntity();
            entity.setId(302L);
            entity.setInstitutionId(request.institutionId());
            entity.setCategoryId(request.categoryId());
            entity.setCourseCode(request.courseCode());
            entity.setCourseName(request.courseName());
            return entity;
        });
        given(classTypeService.createClassType(any())).willAnswer(invocation -> {
            ClassTypeCreateRequest request = invocation.getArgument(0);
            ClassTypeEntity entity = new ClassTypeEntity();
            entity.setId(303L);
            entity.setInstitutionId(request.institutionId());
            entity.setTypeCode(request.typeCode());
            entity.setTypeName(request.typeName());
            entity.setMinStudents(request.minStudents());
            entity.setMaxStudents(request.maxStudents());
            return entity;
        });

        mockMvc.perform(post("/api/education/course-categories")
                .header("Authorization", "Bearer stub-access-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "institution_id": "INST-001",
                      "category_code": "CAT-001",
                      "category_name": "艺术",
                      "sort_order": 5
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.institutionId").value(1))
            .andExpect(jsonPath("$.data.categoryCode").value("CAT-001"));

        mockMvc.perform(post("/api/education/courses")
                .header("Authorization", "Bearer stub-access-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "institution_id": "INST-001",
                      "category_id": "CAT-001",
                      "course_code": "COURSE-001",
                      "course_name": "钢琴启蒙",
                      "subject_name": "音乐"
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.institutionId").value(1))
            .andExpect(jsonPath("$.data.categoryId").value(1))
            .andExpect(jsonPath("$.data.courseCode").value("COURSE-001"));

        mockMvc.perform(post("/api/education/class-types")
                .header("Authorization", "Bearer stub-access-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "institution_id": "INST-001",
                      "type_code": "ONE_TO_FOUR",
                      "type_name": "1对4",
                      "min_students": 2,
                      "max_students": 4
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.institutionId").value(1))
            .andExpect(jsonPath("$.data.typeCode").value("ONE_TO_FOUR"))
            .andExpect(jsonPath("$.data.maxStudents").value(4));
    }

    @Test
    void createClassTeacherAndStudentParentAcceptSnakeCasePayload() throws Exception {
        given(classTeacherService.createClassTeacher(any())).willAnswer(invocation -> {
            ClassTeacherCreateRequest request = invocation.getArgument(0);
            ClassTeacherEntity entity = new ClassTeacherEntity();
            entity.setId(401L);
            entity.setInstitutionId(request.institutionId());
            entity.setClassId(request.classId());
            entity.setTeacherId(request.teacherId());
            entity.setTeacherRole(request.teacherRole());
            entity.setIsPrimary(request.isPrimary());
            return entity;
        });
        given(studentParentService.createStudentParent(any())).willAnswer(invocation -> {
            StudentParentCreateRequest request = invocation.getArgument(0);
            StudentParentEntity entity = new StudentParentEntity();
            entity.setId(402L);
            entity.setInstitutionId(request.institutionId());
            entity.setStudentId(request.studentId());
            entity.setParentName(request.parentName());
            entity.setParentPhone(request.parentPhone());
            entity.setIsPrimary(request.isPrimary());
            return entity;
        });

        mockMvc.perform(post("/api/education/class_teacher")
                .header("Authorization", "Bearer stub-access-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "institution_id": "INST-001",
                      "class_id": "CLS-001",
                      "teacher_id": "TCH-001",
                      "teacher_role": "assistant",
                      "is_primary": true
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.classId").value(1))
            .andExpect(jsonPath("$.data.teacherId").value(1))
            .andExpect(jsonPath("$.data.teacherRole").value("assistant"))
            .andExpect(jsonPath("$.data.isPrimary").value(true));

        mockMvc.perform(post("/api/education/student_parent")
                .header("Authorization", "Bearer stub-access-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "institution_id": "INST-001",
                      "student_id": "ST-001",
                      "parent_name": "李妈妈",
                      "parent_phone": "13900000000",
                      "is_primary": true
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.studentId").value(1))
            .andExpect(jsonPath("$.data.parentName").value("李妈妈"))
            .andExpect(jsonPath("$.data.isPrimary").value(true));

        given(classTeacherService.updateClassTeacher(any(), any())).willAnswer(invocation -> {
            Long id = invocation.getArgument(0);
            ClassTeacherCreateRequest request = invocation.getArgument(1);
            ClassTeacherEntity entity = new ClassTeacherEntity();
            entity.setId(id);
            entity.setInstitutionId(request.institutionId());
            entity.setClassId(request.classId());
            entity.setTeacherId(request.teacherId());
            entity.setTeacherRole(request.teacherRole());
            entity.setIsPrimary(request.isPrimary());
            return entity;
        });
        given(studentParentService.updateStudentParent(any(), any())).willAnswer(invocation -> {
            Long id = invocation.getArgument(0);
            StudentParentCreateRequest request = invocation.getArgument(1);
            StudentParentEntity entity = new StudentParentEntity();
            entity.setId(id);
            entity.setInstitutionId(request.institutionId());
            entity.setStudentId(request.studentId());
            entity.setParentName(request.parentName());
            entity.setParentPhone(request.parentPhone());
            entity.setIsPrimary(request.isPrimary());
            return entity;
        });

        mockMvc.perform(put("/api/education/class_teacher/401")
                .header("Authorization", "Bearer stub-access-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "institution_id": "INST-001",
                      "class_id": "CLS-001",
                      "teacher_id": "TCH-002",
                      "teacher_role": "lead",
                      "is_primary": true
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(401))
            .andExpect(jsonPath("$.data.teacherId").value(2));

        mockMvc.perform(put("/api/education/student_parent/402")
                .header("Authorization", "Bearer stub-access-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "institution_id": "INST-001",
                      "student_id": "ST-001",
                      "parent_name": "李爸爸",
                      "parent_phone": "13700000000",
                      "is_primary": true
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(402))
            .andExpect(jsonPath("$.data.parentName").value("李爸爸"));

        mockMvc.perform(delete("/api/education/class_teacher/401")
                .header("Authorization", "Bearer stub-access-token"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.message").value("班级教师已删除"));
        verify(classTeacherService).deleteClassTeacher(401L);

        mockMvc.perform(delete("/api/education/student_parent/402")
                .header("Authorization", "Bearer stub-access-token"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.message").value("家长联系人已删除"));
        verify(studentParentService).deleteStudentParent(402L);
    }
}
