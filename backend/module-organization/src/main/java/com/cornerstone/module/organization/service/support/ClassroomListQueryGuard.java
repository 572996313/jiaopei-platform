package com.cornerstone.module.organization.service.support;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.cornerstone.core.auth.context.AuthContext;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.web.ExternalIdParser;
import com.cornerstone.core.system.list.ListQueryContext;
import com.cornerstone.core.system.list.ListQueryGuard;
import com.cornerstone.module.organization.domain.entity.CampusEntity;
import com.cornerstone.module.organization.mapper.CampusMapper;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * 教室通用列表的前置校验 hook（配置键 CLASSROOM_CAMPUS_GUARD）。
 *
 * <p>保持原教室列表的机构/校区归属语义：机构只认登录态，不传校区时汇总本机构全部校区，
 * 传了别家校区直接 403，本机构没有校区时返回空；受限角色的校区白名单由后续
 * {@code data_scope_resource_key=jp_classroom} 数据范围继续收窄。</p>
 */
@Component
public class ClassroomListQueryGuard implements ListQueryGuard {

    public static final String KEY = "CLASSROOM_CAMPUS_GUARD";

    private final CampusMapper campusMapper;

    public ClassroomListQueryGuard(CampusMapper campusMapper) {
        this.campusMapper = campusMapper;
    }

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public boolean apply(ListQueryContext context) {
        // 机构只认登录态：不传 campusId 时按本机构全部校区汇总，绝不允许拿它读别家的教室
        Long operatorInstitutionId = AuthContext.requireUser().orgId();
        Long institutionId = InstitutionScopeGuard.resolveForQuery(operatorInstitutionId, "教室");
        List<Long> campusIds = listInstitutionCampusIds(institutionId);
        QueryWrapper<Object> wrapper = context.wrapper();
        String campusColumn = context.definition().column("campusId");
        Long campusId = ExternalIdParser.parseOptional(context.param("campusId"), "campusId");
        if (campusId != null) {
            // 传了别家的校区 id 就什么都别回，而不是把别家的教室列出来
            if (!campusIds.contains(campusId)) {
                throw new BusinessException(ResultCode.FORBIDDEN, "无权访问其他机构的教室数据");
            }
            CampusScopeGuard.assertCampus(campusId, "教室");
            wrapper.eq(campusColumn, campusId);
            return true;
        }
        if (campusIds.isEmpty()) {
            // 不传校区 = 本机构全部校区的汇总；本机构还没建校区就没有教室可列
            return false;
        }
        wrapper.in(campusColumn, campusIds);
        return true;
    }

    private List<Long> listInstitutionCampusIds(Long institutionId) {
        if (institutionId == null) {
            throw new BusinessException(ResultCode.FORBIDDEN, "未识别当前账号所属机构，无法读取教室");
        }
        return campusMapper.selectList(new LambdaQueryWrapper<CampusEntity>()
                .select(CampusEntity::getId)
                .eq(CampusEntity::getInstitutionId, institutionId))
            .stream()
            .map(CampusEntity::getId)
            .toList();
    }
}
