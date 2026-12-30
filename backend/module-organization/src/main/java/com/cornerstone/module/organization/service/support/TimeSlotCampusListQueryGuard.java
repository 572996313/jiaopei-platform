package com.cornerstone.module.organization.service.support;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.cornerstone.core.auth.scope.OrgScopeSupport;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.web.ExternalIdParser;
import com.cornerstone.core.system.list.ListQueryContext;
import com.cornerstone.core.system.list.ListQueryGuard;
import com.cornerstone.module.organization.domain.entity.CampusEntity;
import com.cornerstone.module.organization.mapper.CampusMapper;
import java.util.Objects;
import org.springframework.stereotype.Component;

/**
 * 节次通用列表的前置校验 hook（配置键 TIME_SLOT_CAMPUS_GUARD）。
 *
 * <p>保持原节次列表的校区语义：传 campusId 时只看「本校区 + 机构通用（campus_id 为空）」，
 * 与自动排课引擎取节次的口径一致；校区必须存在且属于当前机构，机构维度由配置里的
 * ORG_SCOPE 固定过滤收窄，这里只做归属校验。机构通用时段对受限角色不可写，读侧
 * 白名单由 {@code data_scope_resource_key=jp_time_slot} 数据范围继续收窄。</p>
 */
@Component
public class TimeSlotCampusListQueryGuard implements ListQueryGuard {

    public static final String KEY = "TIME_SLOT_CAMPUS_GUARD";

    private final CampusMapper campusMapper;

    public TimeSlotCampusListQueryGuard(CampusMapper campusMapper) {
        this.campusMapper = campusMapper;
    }

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public boolean apply(ListQueryContext context) {
        Long campusId = ExternalIdParser.parseOptional(context.param("campusId"), "campusId");
        if (campusId == null) {
            // 不传校区 = 整个机构范围（含机构通用时段），交给 ORG_SCOPE 与数据范围收窄
            return true;
        }
        // 机构解析口径与 ORG_SCOPE 固定过滤完全一致，保证这里比对的就是过滤用的那家机构
        Long institutionId = OrgScopeSupport.resolveForQuery(
            ExternalIdParser.parseOptional(context.param("institutionId"), "institutionId"), "时间段");
        CampusEntity campus = campusMapper.selectById(campusId);
        if (campus == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "校区不存在：" + campusId);
        }
        if (!Objects.equals(campus.getInstitutionId(), institutionId)) {
            throw new BusinessException(ResultCode.FORBIDDEN, "无权访问其他机构的时间段数据");
        }
        CampusScopeGuard.assertCampus(campusId, "时间段");
        QueryWrapper<Object> wrapper = context.wrapper();
        String campusColumn = context.definition().column("campusId");
        // 本校区 + 机构通用（campus_id 为空），机构通用节次所有校区都会用到
        wrapper.and(scope -> scope.eq(campusColumn, campusId).or().isNull(campusColumn));
        return true;
    }
}
