package com.cornerstone.module.organization;

import com.cornerstone.support.DataScopeTestSupport;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cornerstone.core.common.api.PageResult;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.module.organization.domain.entity.CampusEntity;
import com.cornerstone.module.organization.domain.entity.ClassroomEntity;
import com.cornerstone.core.tenant.domain.InstitutionEntity;
import com.cornerstone.module.organization.domain.entity.TermEntity;
import com.cornerstone.module.organization.domain.entity.TimeSlotEntity;
import com.cornerstone.module.organization.dto.ClassroomCreateRequest;
import com.cornerstone.module.organization.dto.TermCreateRequest;
import com.cornerstone.module.organization.dto.TimeSlotCreateRequest;
import com.cornerstone.module.organization.dto.TimeSlotPageQuery;
import com.cornerstone.module.organization.mapper.CampusMapper;
import com.cornerstone.module.organization.mapper.ClassroomMapper;
import com.cornerstone.core.tenant.mapper.InstitutionMapper;
import com.cornerstone.module.organization.mapper.TermMapper;
import com.cornerstone.module.organization.mapper.TimeSlotMapper;
import com.cornerstone.core.system.service.SystemDictService;
import com.cornerstone.module.organization.service.impl.ClassroomServiceImpl;
import com.cornerstone.module.organization.service.impl.TermServiceImpl;
import com.cornerstone.module.organization.service.support.DictValueValidator;

import com.cornerstone.module.organization.service.impl.TimeSlotServiceImpl;
import com.cornerstone.support.CodeRuleTestSupport;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrganizationSecondMainlineValidationTest {

    @BeforeAll
    static void initEntityTableInfo() {
        // 单测环境没有 MyBatis 启动流程，手动注册实体元数据，教室列表的校区收窄 wrapper 才能解析出列名
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, ClassroomEntity.class);
        TableInfoHelper.initTableInfo(assistant, CampusEntity.class);
    }

    @Mock
    private ClassroomMapper classroomMapper;

    @Mock
    private CampusMapper campusMapper;

    @Mock
    private TermMapper termMapper;

    @Mock
    private InstitutionMapper institutionMapper;

    @Mock
    private TimeSlotMapper timeSlotMapper;

    @Test
    void createClassroomRejectsDuplicateCodeInCampus() {
        ClassroomServiceImpl service = new ClassroomServiceImpl(classroomMapper, campusMapper, new DictValueValidator(mock(SystemDictService.class)), CodeRuleTestSupport.unconfiguredRules(),
            DataScopeTestSupport.applier());
        when(campusMapper.selectById(1L)).thenReturn(new CampusEntity());
        when(classroomMapper.selectCount(any())).thenReturn(1L);

        assertThrows(BusinessException.class, () -> service.createClassroom(classroomRequest("ROOM001", "一号教室")));

        verify(classroomMapper, never()).insert(any(ClassroomEntity.class));
    }

    @Test
    void createClassroomRejectsNegativeArea() {
        ClassroomServiceImpl service = new ClassroomServiceImpl(classroomMapper, campusMapper, new DictValueValidator(mock(SystemDictService.class)), CodeRuleTestSupport.unconfiguredRules(),
            DataScopeTestSupport.applier());
        when(campusMapper.selectById(1L)).thenReturn(new CampusEntity());
        when(classroomMapper.selectCount(any())).thenReturn(0L, 0L);

        ClassroomCreateRequest request = new ClassroomCreateRequest(
            1L,
            "ROOM002",
            "二号教室",
            null,
            null,
            30,
            BigDecimal.valueOf(-1),
            null,
            null,
            null,
            null
        );
        assertThrows(BusinessException.class, () -> service.createClassroom(request));

        verify(classroomMapper, never()).insert(any(ClassroomEntity.class));
    }

    @Test
    void createTermRejectsDuplicateNameInInstitution() {
        TermServiceImpl service = new TermServiceImpl(termMapper, institutionMapper, new DictValueValidator(mock(SystemDictService.class)), CodeRuleTestSupport.unconfiguredRules());
        when(institutionMapper.selectById(1L)).thenReturn(new InstitutionEntity());
        when(termMapper.selectCount(any())).thenReturn(0L, 1L);

        assertThrows(BusinessException.class, () -> service.createTerm(termRequest(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 7, 1))));

        verify(termMapper, never()).insert(any(TermEntity.class));
    }

    @Test
    void createTermRejectsInvalidDateRange() {
        TermServiceImpl service = new TermServiceImpl(termMapper, institutionMapper, new DictValueValidator(mock(SystemDictService.class)), CodeRuleTestSupport.unconfiguredRules());
        when(institutionMapper.selectById(1L)).thenReturn(new InstitutionEntity());

        assertThrows(BusinessException.class, () -> service.createTerm(termRequest(LocalDate.of(2026, 9, 1), LocalDate.of(2026, 7, 1))));

        verify(termMapper, never()).insert(any(TermEntity.class));
    }

    @Test
    void createTermDefaultsToActiveWhenStatusMissing() {
        // 新建学期是马上要排课、建台账的：默认启用，不用了再停用
        TermServiceImpl service = new TermServiceImpl(termMapper, institutionMapper, new DictValueValidator(mock(SystemDictService.class)), CodeRuleTestSupport.unconfiguredRules());
        when(institutionMapper.selectById(1L)).thenReturn(new InstitutionEntity());
        when(termMapper.selectCount(any())).thenReturn(0L);
        ArgumentCaptor<TermEntity> captor = ArgumentCaptor.forClass(TermEntity.class);

        service.createTerm(termRequest(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 7, 1)));

        verify(termMapper).insert(captor.capture());
        assertEquals("active", captor.getValue().getStatus());
    }

    @Test
    void createTimeSlotRejectsDurationMismatch() {
        TimeSlotServiceImpl service = new TimeSlotServiceImpl(timeSlotMapper, institutionMapper, campusMapper,
            new DictValueValidator(mock(SystemDictService.class)), CodeRuleTestSupport.unconfiguredRules(),
            DataScopeTestSupport.applier());
        when(institutionMapper.selectById(1L)).thenReturn(new InstitutionEntity());

        TimeSlotCreateRequest request = timeSlotRequest(45);
        assertThrows(BusinessException.class, () -> service.createTimeSlot(1L, request));

        verify(timeSlotMapper, never()).insert(any(TimeSlotEntity.class));
    }

    @Test
    void createTimeSlotRejectsDuplicateSlotCodeInInstitution() {
        TimeSlotServiceImpl service = new TimeSlotServiceImpl(timeSlotMapper, institutionMapper, campusMapper,
            new DictValueValidator(mock(SystemDictService.class)), CodeRuleTestSupport.unconfiguredRules(),
            DataScopeTestSupport.applier());
        when(institutionMapper.selectById(1L)).thenReturn(new InstitutionEntity());
        when(timeSlotMapper.selectCount(any())).thenReturn(1L);

        assertThrows(BusinessException.class, () -> service.createTimeSlot(1L, timeSlotRequest(60)));

        verify(timeSlotMapper, never()).insert(any(TimeSlotEntity.class));
    }

    /** 传别人的校区 id 就能探到它的节次安排，所以列表侧同样要校验归属 */
    @Test
    void listTimeSlotsRejectsCampusOfAnotherInstitution() {
        TimeSlotServiceImpl service = new TimeSlotServiceImpl(timeSlotMapper, institutionMapper, campusMapper,
            new DictValueValidator(mock(SystemDictService.class)), CodeRuleTestSupport.unconfiguredRules(),
            DataScopeTestSupport.applier());
        CampusEntity foreignCampus = new CampusEntity();
        foreignCampus.setInstitutionId(2L);
        when(campusMapper.selectById(99L)).thenReturn(foreignCampus);

        BusinessException error = assertThrows(BusinessException.class,
            () -> service.listTimeSlots(1L, 1L, 99L, null));

        assertEquals(ResultCode.FORBIDDEN, error.getResultCode());
        verify(timeSlotMapper, never()).selectList(any());
    }

    @Test
    void listTimeSlotsRejectsUnknownCampus() {
        TimeSlotServiceImpl service = new TimeSlotServiceImpl(timeSlotMapper, institutionMapper, campusMapper,
            new DictValueValidator(mock(SystemDictService.class)), CodeRuleTestSupport.unconfiguredRules(),
            DataScopeTestSupport.applier());
        when(campusMapper.selectById(99L)).thenReturn(null);

        BusinessException error = assertThrows(BusinessException.class,
            () -> service.listTimeSlots(1L, 1L, 99L, null));

        assertEquals(ResultCode.NOT_FOUND, error.getResultCode());
        verify(timeSlotMapper, never()).selectList(any());
    }

    /** 查询区筛选走通用 conditions 协议：整表开放后普通列直接按 isNull/eq 收窄，范围条件仍在 */
    @Test
    void listTimeSlotsAppliesConditionsOnTopOfScope() {
        TimeSlotServiceImpl service = new TimeSlotServiceImpl(timeSlotMapper, institutionMapper, campusMapper,
            new DictValueValidator(mock(SystemDictService.class)), CodeRuleTestSupport.unconfiguredRules(),
            DataScopeTestSupport.applier());
        when(timeSlotMapper.selectList(any())).thenReturn(List.of());

        service.listTimeSlots(1L, 1L, null, """
            [{"field":"templateId","op":"isNull"},
             {"field":"weekday","op":"eq","value":"3"},
             {"field":"slotType","op":"in","values":["teaching","self_study"]}]
            """);

        ArgumentCaptor<QueryWrapper> captor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(timeSlotMapper).selectList(captor.capture());
        QueryWrapper<?> wrapper = captor.getValue();
        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("institution_id ="), sql);
        assertTrue(sql.contains("template_id IS NULL"), sql);
        assertTrue(sql.contains("weekday ="), sql);
        assertTrue(sql.contains("slot_type IN"), sql);
        var values = wrapper.getParamNameValuePairs().values();
        assertTrue(values.contains(1L) && values.contains(3L), "参数应包含机构与星期：" + values);
    }

    /** 整表开放也会跳过机构/校区范围列：客户端拿它当筛选条件直接拒绝，不能绕过范围 */
    @Test
    void listTimeSlotsRejectsScopeColumnsInConditions() {
        TimeSlotServiceImpl service = new TimeSlotServiceImpl(timeSlotMapper, institutionMapper, campusMapper,
            new DictValueValidator(mock(SystemDictService.class)), CodeRuleTestSupport.unconfiguredRules(),
            DataScopeTestSupport.applier());

        BusinessException error = assertThrows(BusinessException.class,
            () -> service.listTimeSlots(1L, 1L, null,
                "[{\"field\":\"institutionId\",\"op\":\"eq\",\"value\":\"2\"}]"));

        assertEquals(ResultCode.BAD_REQUEST, error.getResultCode());
        assertTrue(error.getMessage().contains("不支持的查询字段"), error.getMessage());
        verify(timeSlotMapper, never()).selectList(any());
    }

    /** 列表页改分页后：范围、conditions、默认序照样叠加在同一条 SQL，分页参数只决定页大小 */
    @Test
    void pageTimeSlotsAppliesScopeConditionsAndDefaultOrder() {
        TimeSlotServiceImpl service = new TimeSlotServiceImpl(timeSlotMapper, institutionMapper, campusMapper,
            new DictValueValidator(mock(SystemDictService.class)), CodeRuleTestSupport.unconfiguredRules(),
            DataScopeTestSupport.applier());
        when(timeSlotMapper.selectPage(any(), any())).thenReturn(new Page<>(2, 20));
        TimeSlotPageQuery query = new TimeSlotPageQuery();
        query.setPage(2);
        query.setPageSize(20);
        query.setConditions("[{\"field\":\"weekday\",\"op\":\"eq\",\"value\":\"3\"}]");

        PageResult<TimeSlotEntity> result = service.pageTimeSlots(1L, query);

        ArgumentCaptor<QueryWrapper> captor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(timeSlotMapper).selectPage(any(), captor.capture());
        QueryWrapper<?> wrapper = captor.getValue();
        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("institution_id ="), sql);
        assertTrue(sql.contains("weekday ="), sql);
        assertTrue(wrapper.getParamNameValuePairs().containsValue(1L), sql);
        assertTrue(wrapper.getParamNameValuePairs().containsValue(3L), sql);
        // 不点表头时按星期 → 排序号 → 开始时间阅读顺序，主键兜底保证翻页稳定
        int weekdayIndex = sql.indexOf("ORDER BY weekday");
        assertTrue(weekdayIndex >= 0, sql);
        int sortNoIndex = sql.indexOf("sort_no ASC", weekdayIndex);
        int startTimeIndex = sql.indexOf("start_time ASC", weekdayIndex);
        assertTrue(sortNoIndex > weekdayIndex && startTimeIndex > sortNoIndex, sql);
        assertEquals(2, result.page());
        assertEquals(20, result.pageSize());
    }

    /** 全站范围「全部校区」会走到这条路：只能看本机构校区里的教室 */
    @Test
    void listClassroomsWithoutCampusStaysInsideOwnInstitution() {
        ClassroomServiceImpl service = new ClassroomServiceImpl(classroomMapper, campusMapper,
            new DictValueValidator(mock(SystemDictService.class)), CodeRuleTestSupport.unconfiguredRules(),
            DataScopeTestSupport.applier());
        when(campusMapper.selectList(any())).thenReturn(List.of(campus(1L), campus(2L)));
        when(classroomMapper.selectList(any())).thenReturn(List.of());

        service.listClassrooms(1L, null, null);

        ArgumentCaptor<QueryWrapper> captor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(classroomMapper).selectList(captor.capture());
        QueryWrapper wrapper = captor.getValue();
        // MP 的条件参数在渲染 SQL 片段时才注册，需先触发渲染再断言
        wrapper.getSqlSegment();
        var values = wrapper.getParamNameValuePairs().values();
        assertTrue(values.contains(1L) && values.contains(2L),
            "不传校区时必须按本机构校区集合收窄，实际参数：" + values);
    }

    /** 拿别家的校区 id 来探它的教室，直接拒绝 */
    @Test
    void listClassroomsRejectsCampusOfAnotherInstitution() {
        ClassroomServiceImpl service = new ClassroomServiceImpl(classroomMapper, campusMapper,
            new DictValueValidator(mock(SystemDictService.class)), CodeRuleTestSupport.unconfiguredRules(),
            DataScopeTestSupport.applier());
        when(campusMapper.selectList(any())).thenReturn(List.of(campus(1L)));

        BusinessException error =
            assertThrows(BusinessException.class, () -> service.listClassrooms(1L, 999L, null));

        assertEquals(ResultCode.FORBIDDEN, error.getResultCode());
        verify(classroomMapper, never()).selectList(any());
    }

    /** 本机构还没建校区就没有教室可列，也不该去查全库 */
    @Test
    void listClassroomsSkipsQueryWhenInstitutionHasNoCampus() {
        ClassroomServiceImpl service = new ClassroomServiceImpl(classroomMapper, campusMapper,
            new DictValueValidator(mock(SystemDictService.class)), CodeRuleTestSupport.unconfiguredRules(),
            DataScopeTestSupport.applier());
        when(campusMapper.selectList(any())).thenReturn(List.of());

        assertEquals(0, service.listClassrooms(1L, null, null).size());

        verify(classroomMapper, never()).selectList(any());
    }

    private CampusEntity campus(Long id) {
        CampusEntity campus = new CampusEntity();
        campus.setId(id);
        return campus;
    }

    private ClassroomCreateRequest classroomRequest(String code, String name) {
        return new ClassroomCreateRequest(
            1L,
            code,
            name,
            null,
            null,
            30,
            BigDecimal.ZERO,
            null,
            null,
            null,
            null
        );
    }

    private TermCreateRequest termRequest(LocalDate startDate, LocalDate endDate) {
        return new TermCreateRequest(
            1L,
            "TERM2026S",
            "2026 春季班",
            "2026",
            null,
            startDate,
            endDate,
            null,
            null,
            null,
            null,
            null
        );
    }

    private TimeSlotCreateRequest timeSlotRequest(Integer durationMinutes) {
        return new TimeSlotCreateRequest(
            1L,
            null,
            "SLOT001",
            "周一晚间",
            1,
            LocalTime.of(19, 0),
            LocalTime.of(20, 0),
            durationMinutes,
            null,
            null,
            null,
            null,
            null
        );
    }
}
