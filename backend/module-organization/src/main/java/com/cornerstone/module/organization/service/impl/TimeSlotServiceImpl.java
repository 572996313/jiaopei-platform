package com.cornerstone.module.organization.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cornerstone.core.auth.scope.DataScopeApplier;
import com.cornerstone.core.common.api.PageResult;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.model.QueryConditionSupport;
import com.cornerstone.core.common.model.QueryDefinition;
import com.cornerstone.core.common.status.CommonStatus;
import com.cornerstone.module.organization.domain.entity.CampusEntity;
import com.cornerstone.core.tenant.domain.InstitutionEntity;
import com.cornerstone.module.organization.domain.entity.TimeSlotEntity;
import com.cornerstone.module.organization.dto.TimeSlotCreateRequest;
import com.cornerstone.module.organization.dto.TimeSlotPageQuery;
import com.cornerstone.module.organization.dto.TimeSlotUpdateRequest;
import com.cornerstone.module.organization.service.support.DictValueValidator;
import com.cornerstone.module.organization.mapper.CampusMapper;
import com.cornerstone.core.tenant.mapper.InstitutionMapper;
import com.cornerstone.module.organization.mapper.TimeSlotMapper;
import com.cornerstone.core.system.service.CodeRuleService;
import com.cornerstone.module.organization.service.TimeSlotService;
import com.cornerstone.module.organization.service.support.CampusScopeGuard;
import com.cornerstone.module.organization.service.support.OrganizationDataScopeResourceContributor;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

@Service
public class TimeSlotServiceImpl implements TimeSlotService {

    /** 时段类型未选时的回落值，与 jp_time_slot.slot_type 的列默认值一致 */
    private static final String DEFAULT_SLOT_TYPE = "teaching";

    /**
     * 整表开放查询定义：持久化列（来源模板、星期、类型、状态、起止时间等）自动可查可排，
     * 列表配置 query_json 加筛选项时不再改后端；机构/校区/删除标识等范围列自动不开放。
     * 默认序与页面不点表头时的阅读顺序一致：星期 → 排序号 → 开始时间，主键作稳定兜底。
     */
    private static final QueryDefinition<TimeSlotEntity> QUERY =
        QueryDefinition.open(TimeSlotEntity.class)
            .defaultSorts(
                new QueryDefinition.SortKey("weekday", true),
                new QueryDefinition.SortKey("sortNo", true),
                new QueryDefinition.SortKey("startTime", true));

    private final TimeSlotMapper timeSlotMapper;
    private final InstitutionMapper institutionMapper;
    private final CampusMapper campusMapper;
    private final DictValueValidator dictValueValidator;
    private final CodeRuleService codeRuleService;
    private final DataScopeApplier dataScopeApplier;

    public TimeSlotServiceImpl(TimeSlotMapper timeSlotMapper, InstitutionMapper institutionMapper,
                               CampusMapper campusMapper, DictValueValidator dictValueValidator,
                               CodeRuleService codeRuleService, DataScopeApplier dataScopeApplier) {
        this.timeSlotMapper = timeSlotMapper;
        this.institutionMapper = institutionMapper;
        this.campusMapper = campusMapper;
        this.dictValueValidator = dictValueValidator;
        this.codeRuleService = codeRuleService;
        this.dataScopeApplier = dataScopeApplier;
    }

    @Override
    public List<TimeSlotEntity> listTimeSlots(Long operatorInstitutionId, Long institutionId, Long campusId,
                                              String conditions) {
        QueryWrapper<TimeSlotEntity> wrapper = scopedWrapper(operatorInstitutionId, institutionId, campusId);
        // 查询区筛选：通用 conditions 协议，叠加在范围之后只做 AND 收窄；字段与操作符按白名单校验
        QueryConditionSupport.apply(wrapper, conditions, QUERY.conditionSpecs());
        wrapper.orderByAsc(QUERY.column("weekday"))
            .orderByAsc(QUERY.column("sortNo"))
            .orderByAsc(QUERY.column("startTime"));
        return timeSlotMapper.selectList(wrapper);
    }

    @Override
    public PageResult<TimeSlotEntity> pageTimeSlots(Long operatorInstitutionId, TimeSlotPageQuery query) {
        QueryWrapper<TimeSlotEntity> wrapper =
            scopedWrapper(operatorInstitutionId, query.getInstitutionId(), query.getCampusId());
        // conditions + 客户端排序 + 默认序（星期 → 排序号 → 开始时间，主键兜底）一次应用
        QUERY.apply(wrapper, query);
        Page<TimeSlotEntity> page = timeSlotMapper.selectPage(
            query.toPage(), wrapper);
        return PageResult.of(page, page.getRecords());
    }

    /**
     * 列表分页与全量数组共用的范围收窄：机构强制隔离 + 校区归属校验 + 受限角色校区范围。
     * 之后才能叠加客户端 conditions，保证任何筛选都只收窄、不放宽。
     */
    private QueryWrapper<TimeSlotEntity> scopedWrapper(Long operatorInstitutionId, Long institutionId,
                                                       Long campusId) {
        Long effectiveInstitutionId = resolveInstitutionId(operatorInstitutionId, institutionId);
        QueryWrapper<TimeSlotEntity> wrapper = QUERY.newWrapper();
        wrapper.eq(QUERY.column("institutionId"), effectiveInstitutionId);
        if (campusId != null) {
            validateCampusScope(effectiveInstitutionId, campusId);
            // 本校区 + 机构通用（campus_id 为空），与自动排课引擎取节次的口径一致
            String campusColumn = QUERY.column("campusId");
            wrapper.and(scope -> scope.eq(campusColumn, campusId).or().isNull(campusColumn));
        }
        // 受限角色：机构通用时段 + 授权校区的时段；机构维度按资源声明叠加
        dataScopeApplier.apply(wrapper, OrganizationDataScopeResourceContributor.TIME_SLOT);
        return wrapper;
    }

    /** 校区必须属于这家机构，否则传别人的校区 id 就能探到它的节次安排 */
    private void validateCampusScope(Long institutionId, Long campusId) {
        CampusEntity campus = campusMapper.selectById(campusId);
        if (campus == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "校区不存在：" + campusId);
        }
        if (!Objects.equals(campus.getInstitutionId(), institutionId)) {
            throw new BusinessException(ResultCode.FORBIDDEN, "无权访问其他机构的时间段数据");
        }
        CampusScopeGuard.assertCampus(campusId, "时间段");
    }

    @Override
    public TimeSlotEntity createTimeSlot(Long operatorInstitutionId, TimeSlotCreateRequest request) {
        assertSameInstitution(operatorInstitutionId, request.institutionId());
        InstitutionEntity institution = institutionMapper.selectById(request.institutionId());
        if (institution == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "机构不存在：" + request.institutionId());
        }
        if (request.campusId() != null) {
            CampusEntity campus = campusMapper.selectById(request.campusId());
            if (campus == null) {
                throw new BusinessException(ResultCode.NOT_FOUND, "校区不存在：" + request.campusId());
            }
            if (!Objects.equals(campus.getInstitutionId(), request.institutionId())) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "校区不属于该机构：" + campus.getCampusCode());
            }
            CampusScopeGuard.assertCampus(request.campusId(), "时间段");
        } else {
            // campus_id 为空是机构通用时段，所有校区都会用到，受限角色不能动
            CampusScopeGuard.assertUnrestricted("维护机构通用的时间段");
        }
        if (!request.startTime().isBefore(request.endTime())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "开始时间必须早于结束时间");
        }
        long minutes = ChronoUnit.MINUTES.between(request.startTime(), request.endTime());
        if (minutes != request.durationMinutes()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "时长(分钟)必须与开始时间和结束时间一致");
        }
        String slotCode = codeRuleService.resolveForCreate("time_slot", request.slotCode());
        String slotName = normalize(request.slotName());
        assertUniqueSlotCode(request.institutionId(), request.campusId(), request.weekday(), slotCode, null);
        assertUniqueSlotName(request.institutionId(), request.campusId(), request.weekday(), slotName, null);

        TimeSlotEntity entity = new TimeSlotEntity();
        entity.setInstitutionId(request.institutionId());
        entity.setCampusId(request.campusId());
        entity.setSlotCode(slotCode);
        entity.setSlotName(slotName);
        entity.setWeekday(request.weekday());
        entity.setStartTime(request.startTime());
        entity.setEndTime(request.endTime());
        entity.setDurationMinutes(request.durationMinutes());
        String slotType = dictValueValidator.validate("slot_type", "时段类型", request.slotType());
        entity.setSlotType(slotType == null ? DEFAULT_SLOT_TYPE : slotType);
        entity.setApplicableScene(request.applicableScene());
        entity.setStatus(CommonStatus.requireValidOrDefault("节次状态", request.status()));
        entity.setSortNo(request.sortNo());
        entity.setRemark(request.remark());
        entity.setDeleted(Boolean.FALSE);
        try {
            timeSlotMapper.insert(entity);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "该机构/校区/星期下时间段编码或名称已存在：" + slotCode);
        }
        return entity;
    }

    @Override
    public TimeSlotEntity updateTimeSlot(Long operatorInstitutionId, Long id, TimeSlotUpdateRequest request) {
        TimeSlotEntity existing = requireTimeSlot(operatorInstitutionId, id);
        Long campusId = request.campusId() == null ? existing.getCampusId() : request.campusId();
        Long validatingCampusId = campusId;
        if (request.campusId() != null && !Objects.equals(existing.getCampusId(), request.campusId())) {
            CampusEntity campus = campusMapper.selectById(request.campusId());
            if (campus == null) {
                throw new BusinessException(ResultCode.NOT_FOUND, "校区不存在：" + request.campusId());
            }
            if (!Objects.equals(campus.getInstitutionId(), existing.getInstitutionId())) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "校区不属于该机构：" + campus.getCampusCode());
            }
            CampusScopeGuard.assertCampus(request.campusId(), "时间段");
            existing.setCampusId(request.campusId());
        }
        LocalTime startTime = request.startTime() == null ? existing.getStartTime() : request.startTime();
        LocalTime endTime = request.endTime() == null ? existing.getEndTime() : request.endTime();
        Integer durationMinutes = request.durationMinutes() == null ? existing.getDurationMinutes() : request.durationMinutes();
        if (!startTime.isBefore(endTime)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "开始时间必须早于结束时间");
        }
        long minutes = ChronoUnit.MINUTES.between(startTime, endTime);
        if (minutes != durationMinutes) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "时长(分钟)必须与开始时间和结束时间一致");
        }
        Integer weekday = request.weekday() == null ? existing.getWeekday() : request.weekday();
        if (request.weekday() != null && (request.weekday() < 1 || request.weekday() > 7)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "星期必须在1到7之间");
        }
        if (request.slotCode() != null && !request.slotCode().isBlank()) {
            String slotCode = normalize(request.slotCode());
            if (!Objects.equals(existing.getSlotCode(), slotCode)) {
                assertUniqueSlotCode(existing.getInstitutionId(), validatingCampusId, weekday, slotCode, id);
                existing.setSlotCode(slotCode);
            }
        }
        if (request.slotName() != null && !request.slotName().isBlank()) {
            String slotName = normalize(request.slotName());
            if (!Objects.equals(existing.getSlotName(), slotName)) {
                assertUniqueSlotName(existing.getInstitutionId(), validatingCampusId, weekday, slotName, id);
                existing.setSlotName(slotName);
            }
        }
        if (request.weekday() != null) {
            existing.setWeekday(request.weekday());
        }
        if (request.startTime() != null) {
            existing.setStartTime(request.startTime());
        }
        if (request.endTime() != null) {
            existing.setEndTime(request.endTime());
        }
        if (request.durationMinutes() != null) {
            existing.setDurationMinutes(request.durationMinutes());
        }
        if (request.slotType() != null && !request.slotType().isBlank()) {
            existing.setSlotType(dictValueValidator.validate("slot_type", "时段类型", request.slotType()));
        }
        if (request.applicableScene() != null) {
            existing.setApplicableScene(normalizeToNull(request.applicableScene()));
        }
        String status = CommonStatus.requireValidIfPresent("节次状态", request.status());
        if (status != null) {
            existing.setStatus(status);
        }
        if (request.sortNo() != null) {
            existing.setSortNo(request.sortNo());
        }
        if (request.remark() != null) {
            existing.setRemark(normalizeToNull(request.remark()));
        }
        try {
            timeSlotMapper.updateById(existing);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "该机构/校区/星期下时间段编码或名称已存在：" + existing.getSlotCode());
        }
        return existing;
    }

    @Override
    public void deleteTimeSlot(Long operatorInstitutionId, Long id) {
        requireTimeSlot(operatorInstitutionId, id);
        // 唯一键含 deleted,软删残留会永久占用编码/名称;被引用行无法物理删除(外键),引导改用停用
        long refCount = timeSlotMapper.countLessonRefs(id);
        if (refCount > 0) {
            long liveCount = timeSlotMapper.countLiveLessonRefs(id);
            if (liveCount == 0) {
                // 只剩已删除课次留下的墓碑引用:这些课次任何课表页都不显示,操作员在界面上找不到,所以要指明清理入口
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "该时间段只被 " + refCount + " 个已删除的课次引用,点「查看引用」清理后即可删除");
            }
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "该时间段被 " + refCount + " 个课次引用"
                    + (refCount > liveCount ? "(其中 " + (refCount - liveCount) + " 个是已删除的课次)" : "")
                    + ",无法删除,请改为停用");
        }
        timeSlotMapper.deletePhysically(id);
    }

    private TimeSlotEntity requireTimeSlot(Long operatorInstitutionId, Long id) {
        TimeSlotEntity entity = timeSlotMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "时间段不存在：" + id);
        }
        assertSameInstitution(operatorInstitutionId, entity.getInstitutionId());
        CampusScopeGuard.assertNullableCampus(entity.getCampusId(), "时间段");
        return entity;
    }

    /** 租户隔离:机构级参数只作筛选,与登录用户所属机构不符直接拒绝;缺省回落为登录用户机构 */
    private Long resolveInstitutionId(Long operatorInstitutionId, Long requestedInstitutionId) {
        if (requestedInstitutionId == null) {
            return operatorInstitutionId;
        }
        assertSameInstitution(operatorInstitutionId, requestedInstitutionId);
        return requestedInstitutionId;
    }

    private void assertSameInstitution(Long operatorInstitutionId, Long requestedInstitutionId) {
        if (operatorInstitutionId == null || !Objects.equals(operatorInstitutionId, requestedInstitutionId)) {
            throw new BusinessException(ResultCode.FORBIDDEN, "无权访问其他机构的时间段数据");
        }
    }

    private void assertUniqueSlotCode(Long institutionId, Long campusId, Integer weekday, String slotCode, Long excludeId) {
        LambdaQueryWrapper<TimeSlotEntity> wrapper = new LambdaQueryWrapper<TimeSlotEntity>()
            .eq(TimeSlotEntity::getInstitutionId, institutionId)
            .eq(TimeSlotEntity::getSlotCode, slotCode);
        applyScope(wrapper, campusId, weekday, excludeId);
        Long count = timeSlotMapper.selectCount(wrapper);
        if (count != null && count > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "该机构/校区/星期下时间段编码已存在：" + slotCode);
        }
    }

    private void assertUniqueSlotName(Long institutionId, Long campusId, Integer weekday, String slotName, Long excludeId) {
        LambdaQueryWrapper<TimeSlotEntity> wrapper = new LambdaQueryWrapper<TimeSlotEntity>()
            .eq(TimeSlotEntity::getInstitutionId, institutionId)
            .eq(TimeSlotEntity::getSlotName, slotName);
        applyScope(wrapper, campusId, weekday, excludeId);
        Long count = timeSlotMapper.selectCount(wrapper);
        if (count != null && count > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "该机构/校区/星期下时间段名称已存在：" + slotName);
        }
    }

    private void applyScope(LambdaQueryWrapper<TimeSlotEntity> wrapper, Long campusId, Integer weekday, Long excludeId) {
        if (campusId == null) {
            wrapper.isNull(TimeSlotEntity::getCampusId);
        } else {
            wrapper.eq(TimeSlotEntity::getCampusId, campusId);
        }
        if (weekday != null) {
            wrapper.eq(TimeSlotEntity::getWeekday, weekday);
        }
        if (excludeId != null) {
            wrapper.ne(TimeSlotEntity::getId, excludeId);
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
