package com.cornerstone.module.organization.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.cornerstone.core.auth.domain.RoleDataScopeEntity;
import com.cornerstone.core.auth.mapper.RoleDataScopeMapper;
import com.cornerstone.core.auth.scope.DataScopeApplier;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.model.ConditionQuery;
import com.cornerstone.core.common.model.QueryDefinition;
import com.cornerstone.core.common.status.CommonStatus;
import com.cornerstone.core.common.security.DataMasking;
import com.cornerstone.module.organization.domain.entity.CampusEntity;
import com.cornerstone.core.tenant.domain.InstitutionEntity;
import com.cornerstone.module.organization.dto.CampusCreateRequest;
import com.cornerstone.module.organization.dto.CampusUpdateRequest;
import com.cornerstone.module.organization.mapper.CampusMapper;
import com.cornerstone.core.tenant.mapper.InstitutionMapper;
import com.cornerstone.core.system.service.CodeRuleService;
import com.cornerstone.module.organization.service.CampusService;
import com.cornerstone.module.organization.service.support.CampusScopeGuard;
import com.cornerstone.module.organization.service.support.DictValueValidator;
import com.cornerstone.module.organization.service.support.InstitutionScopeGuard;
import com.cornerstone.module.organization.service.support.OrganizationDataScopeResources;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class CampusServiceImpl implements CampusService {

    /**
     * 整表开放查询定义：持久化列自动可查可排，机构等范围列不开放。
     * 默认序与列表不点表头时的阅读顺序一致：排序号 → 校区编码，主键作稳定兜底。
     */
    private static final QueryDefinition<CampusEntity> QUERY =
        QueryDefinition.open(CampusEntity.class)
            .defaultSorts(
                new QueryDefinition.SortKey("sortNo", true),
                new QueryDefinition.SortKey("campusCode", true));

    private final CampusMapper campusMapper;
    private final InstitutionMapper institutionMapper;
    private final DictValueValidator dictValueValidator;
    private final CodeRuleService codeRuleService;
    private final RoleDataScopeMapper roleDataScopeMapper;
    private final DataScopeApplier dataScopeApplier;

    /** 五参构造保留给纯单测：没有角色范围表时跳过删除前的引用检查。 */
    public CampusServiceImpl(CampusMapper campusMapper, InstitutionMapper institutionMapper,
                             DictValueValidator dictValueValidator, CodeRuleService codeRuleService,
                             DataScopeApplier dataScopeApplier) {
        this(campusMapper, institutionMapper, dictValueValidator, codeRuleService, null, dataScopeApplier);
    }

    @Autowired
    public CampusServiceImpl(CampusMapper campusMapper, InstitutionMapper institutionMapper,
                             DictValueValidator dictValueValidator, CodeRuleService codeRuleService,
                             RoleDataScopeMapper roleDataScopeMapper, DataScopeApplier dataScopeApplier) {
        this.campusMapper = campusMapper;
        this.institutionMapper = institutionMapper;
        this.dictValueValidator = dictValueValidator;
        this.codeRuleService = codeRuleService;
        this.roleDataScopeMapper = roleDataScopeMapper;
        this.dataScopeApplier = dataScopeApplier;
    }

    @Override
    public List<CampusEntity> listCampuses(Long institutionId, ConditionQuery query) {
        Long resolvedInstitutionId = InstitutionScopeGuard.resolveForQuery(institutionId, "校区");
        QueryWrapper<CampusEntity> wrapper = QUERY.newWrapper();
        if (resolvedInstitutionId != null) {
            wrapper.eq(QUERY.column("institutionId"), resolvedInstitutionId);
        }
        // 资源声明统一决定要叠加哪些维度：校区白名单 + 机构归属，空白名单仍是 1=0
        dataScopeApplier.apply(wrapper, OrganizationDataScopeResources.CAMPUS);
        // conditions 只能收窄；客户端排序按开放白名单校验，未传时落到默认序
        QUERY.apply(wrapper, query == null ? new ConditionQuery() : query);
        return campusMapper.selectList(wrapper);
    }

    @Override
    public CampusEntity createCampus(CampusCreateRequest request) {
        CampusScopeGuard.assertUnrestricted("新建校区");
        InstitutionScopeGuard.assertOwn(request.institutionId(), "校区");
        InstitutionEntity institution = institutionMapper.selectById(request.institutionId());
        if (institution == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "机构不存在：" + request.institutionId());
        }
        String campusCode = codeRuleService.resolveForCreate("campus", request.campusCode());
        String campusName = normalize(request.campusName());
        assertUniqueCampusCode(request.institutionId(), campusCode, null);
        assertUniqueCampusName(request.institutionId(), campusName, null);

        CampusEntity entity = new CampusEntity();
        entity.setInstitutionId(request.institutionId());
        entity.setCampusCode(campusCode);
        entity.setCampusName(campusName);
        String campusType = dictValueValidator.validate("campus_type", "校区类型", request.campusType());
        entity.setCampusType(campusType == null ? "direct" : campusType);
        entity.setPhone(request.phone());
        entity.setPrincipalName(request.principalName());
        entity.setProvinceCode(request.provinceCode());
        entity.setCityCode(request.cityCode());
        entity.setDistrictCode(request.districtCode());
        entity.setAddress(request.address());
        entity.setCapacityLimit(request.capacityLimit());
        entity.setStatus(CommonStatus.requireValidOrDefault("校区状态", request.status()));
        entity.setOpenedAt(request.openedAt());
        entity.setSortNo(request.sortNo());
        entity.setRemark(request.remark());
        entity.setDeleted(Boolean.FALSE);
        try {
            campusMapper.insert(entity);
        } catch (DuplicateKeyException exception) {
            log.warn("创建校区撞唯一键(编码={}, 名称={})：{}", campusCode, campusName,
                exception.getMostSpecificCause().getMessage());
            throw duplicateKeyException(exception, campusCode, campusName);
        }
        return entity;
    }

    @Override
    public CampusEntity updateCampus(Long id, CampusUpdateRequest request) {
        CampusEntity existing = requireCampus(id);
        InstitutionScopeGuard.assertOwn(existing.getInstitutionId(), "校区");
        CampusScopeGuard.assertCampus(existing.getId(), "校区");
        if (request.campusCode() != null && !request.campusCode().isBlank()) {
            String campusCode = normalize(request.campusCode());
            if (!Objects.equals(existing.getCampusCode(), campusCode)) {
                assertUniqueCampusCode(existing.getInstitutionId(), campusCode, id);
                existing.setCampusCode(campusCode);
            }
        }
        if (request.campusName() != null && !request.campusName().isBlank()) {
            String campusName = normalize(request.campusName());
            if (!Objects.equals(existing.getCampusName(), campusName)) {
                assertUniqueCampusName(existing.getInstitutionId(), campusName, id);
                existing.setCampusName(campusName);
            }
        }
        String campusType = dictValueValidator.validate("campus_type", "校区类型", request.campusType());
        if (campusType != null) {
            existing.setCampusType(campusType);
        }
        if (request.phone() != null) {
            String phone = normalizeToNull(request.phone());
            // 列表掩码回填时保留原电话，避免把掩码文本写进库
            if (!DataMasking.isMasked(phone)) {
                existing.setPhone(phone);
            }
        }
        if (request.principalName() != null) {
            existing.setPrincipalName(normalizeToNull(request.principalName()));
        }
        if (request.provinceCode() != null) {
            existing.setProvinceCode(normalizeToNull(request.provinceCode()));
        }
        if (request.cityCode() != null) {
            existing.setCityCode(normalizeToNull(request.cityCode()));
        }
        if (request.districtCode() != null) {
            existing.setDistrictCode(normalizeToNull(request.districtCode()));
        }
        if (request.address() != null) {
            existing.setAddress(normalizeToNull(request.address()));
        }
        if (request.capacityLimit() != null) {
            existing.setCapacityLimit(request.capacityLimit());
        }
        String status = CommonStatus.requireValidIfPresent("校区状态", request.status());
        if (status != null) {
            existing.setStatus(status);
        }
        if (request.openedAt() != null) {
            existing.setOpenedAt(request.openedAt());
        }
        if (request.sortNo() != null) {
            existing.setSortNo(request.sortNo());
        }
        if (request.remark() != null) {
            existing.setRemark(normalizeToNull(request.remark()));
        }
        try {
            campusMapper.updateById(existing);
        } catch (DuplicateKeyException exception) {
            log.warn("更新校区撞唯一键(id={}, 编码={}, 名称={})：{}", id, existing.getCampusCode(),
                existing.getCampusName(), exception.getMostSpecificCause().getMessage());
            throw duplicateKeyException(exception, existing.getCampusCode(), existing.getCampusName());
        }
        return existing;
    }

    @Override
    public void deleteCampus(Long id) {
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
        CampusEntity existing = requireCampus(id);
        InstitutionScopeGuard.assertOwn(existing.getInstitutionId(), "校区");
        CampusScopeGuard.assertCampus(existing.getId(), "校区");
        // 被角色授权引用的校区不能删：删掉后授权行只剩一个查不到的 ID，角色会静默变成"少一个校区"
        if (roleDataScopeMapper != null) {
            Long refs = roleDataScopeMapper.selectCount(new LambdaQueryWrapper<RoleDataScopeEntity>()
                .eq(RoleDataScopeEntity::getInstitutionId, existing.getInstitutionId())
                .eq(RoleDataScopeEntity::getScopeType, CampusScopeGuard.DIMENSION_KEY)
                .eq(RoleDataScopeEntity::getScopeValue, id));
            if (refs != null && refs > 0) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "该校区仍被 " + refs + " 个角色授权引用，请先在角色授权里移除后再删除");
            }
        }
        campusMapper.deleteById(id);
    }

    private CampusEntity requireCampus(Long id) {
        CampusEntity entity = campusMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "校区不存在：" + id);
        }
        return entity;
    }

    /**
     * 把唯一键冲突翻成操作员看得懂的提示：按撞到的约束名区分编码/名称，并带上冲突的那个值。
     * 唯一键自 V104 起只约束未删除行，与预检（MyBatis-Plus 自动补 deleted = 0）口径一致；
     * 这里只兜并发窗口，认不出约束名时把两个值都报出来。
     */
    private BusinessException duplicateKeyException(DuplicateKeyException exception, String campusCode, String campusName) {
        String detail = exception.getMostSpecificCause().getMessage();
        String raw = detail == null ? "" : detail;
        if (raw.contains("uk_jp_campus_name")) {
            return new BusinessException(ResultCode.BAD_REQUEST, "该机构下已存在校区名称：" + campusName);
        }
        if (raw.contains("uk_jp_campus_code")) {
            return new BusinessException(ResultCode.BAD_REQUEST, "该机构下已存在校区编码：" + campusCode);
        }
        return new BusinessException(ResultCode.BAD_REQUEST,
            "该机构下校区编码 " + campusCode + " 或名称 " + campusName + " 已存在");
    }

    private void assertUniqueCampusCode(Long institutionId, String campusCode, Long excludeId) {
        LambdaQueryWrapper<CampusEntity> wrapper = new LambdaQueryWrapper<CampusEntity>()
            .eq(CampusEntity::getInstitutionId, institutionId)
            .eq(CampusEntity::getCampusCode, campusCode);
        if (excludeId != null) {
            wrapper.ne(CampusEntity::getId, excludeId);
        }
        Long count = campusMapper.selectCount(wrapper);
        if (count != null && count > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "该机构下校区编码已存在：" + campusCode);
        }
    }

    private void assertUniqueCampusName(Long institutionId, String campusName, Long excludeId) {
        LambdaQueryWrapper<CampusEntity> wrapper = new LambdaQueryWrapper<CampusEntity>()
            .eq(CampusEntity::getInstitutionId, institutionId)
            .eq(CampusEntity::getCampusName, campusName);
        if (excludeId != null) {
            wrapper.ne(CampusEntity::getId, excludeId);
        }
        Long count = campusMapper.selectCount(wrapper);
        if (count != null && count > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "该机构下校区名称已存在：" + campusName);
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
