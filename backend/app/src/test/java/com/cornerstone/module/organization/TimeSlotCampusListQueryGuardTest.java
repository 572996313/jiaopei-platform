package com.cornerstone.module.organization;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.model.QueryDefinition;
import com.cornerstone.core.system.list.ListQueryContext;
import com.cornerstone.module.organization.domain.entity.CampusEntity;
import com.cornerstone.module.organization.domain.entity.TimeSlotEntity;
import com.cornerstone.module.organization.mapper.CampusMapper;
import com.cornerstone.module.organization.service.support.TimeSlotCampusListQueryGuard;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

/**
 * 节次通用列表前置校验 hook：不传校区直接放行（交给 ORG_SCOPE 与数据范围收窄），
 * 传校区时校验存在性与机构归属并按「本校区 + 机构通用」收窄——与旧 listTimeSlots 同口径。
 */
@ExtendWith(MockitoExtension.class)
class TimeSlotCampusListQueryGuardTest {

    @BeforeAll
    static void initEntityTableInfo() {
        // 单测环境没有 MyBatis 启动流程，手动注册实体元数据，QueryDefinition 才能解析出列名
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, TimeSlotEntity.class);
        TableInfoHelper.initTableInfo(assistant, CampusEntity.class);
    }

    @Mock
    private CampusMapper campusMapper;

    private TimeSlotCampusListQueryGuard guard;

    @org.junit.jupiter.api.BeforeEach
    void setUp() {
        guard = new TimeSlotCampusListQueryGuard(campusMapper);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void withoutCampusParamPassesThrough() {
        QueryWrapper<Object> wrapper = new QueryWrapper<>();

        assertTrue(guard.apply(context(wrapper, Map.of())));
        assertEquals("", wrapper.getSqlSegment());
    }

    @Test
    void ownCampusAddsCampusOrInstitutionWideCondition() {
        authenticate(1L);
        when(campusMapper.selectById(2L)).thenReturn(campus(2L, 1L));
        QueryWrapper<Object> wrapper = new QueryWrapper<>();

        assertTrue(guard.apply(context(wrapper, Map.of("campusId", "2"))));

        String sql = wrapper.getSqlSegment();
        // 本校区 + 机构通用（campus_id 为空）
        assertTrue(sql.contains("campus_id ="), sql);
        assertTrue(sql.contains("campus_id IS NULL"), sql);
        var values = wrapper.getParamNameValuePairs().values();
        assertTrue(values.contains(2L), "应包含本校区 id：" + values);
    }

    @Test
    void campusOfAnotherInstitutionIsRejected() {
        authenticate(1L);
        when(campusMapper.selectById(99L)).thenReturn(campus(99L, 2L));

        BusinessException error = assertThrows(BusinessException.class,
            () -> guard.apply(context(new QueryWrapper<>(), Map.of("campusId", "99"))));

        assertEquals(ResultCode.FORBIDDEN, error.getResultCode());
    }

    @Test
    void unknownCampusIsRejected() {
        authenticate(1L);
        when(campusMapper.selectById(99L)).thenReturn(null);

        BusinessException error = assertThrows(BusinessException.class,
            () -> guard.apply(context(new QueryWrapper<>(), Map.of("campusId", "99"))));

        assertEquals(ResultCode.NOT_FOUND, error.getResultCode());
    }

    private CampusEntity campus(Long id, Long institutionId) {
        CampusEntity campus = new CampusEntity();
        campus.setId(id);
        campus.setInstitutionId(institutionId);
        return campus;
    }

    private ListQueryContext context(QueryWrapper<Object> wrapper, Map<String, String> params) {
        QueryDefinition<Object> definition = cast(QueryDefinition.open(TimeSlotEntity.class));
        return new ListQueryContext("organization-time-slots", null, definition, wrapper, params, null);
    }

    @SuppressWarnings("unchecked")
    private static QueryDefinition<Object> cast(QueryDefinition<?> definition) {
        return (QueryDefinition<Object>) definition;
    }

    private void authenticate(Long orgId) {
        AuthenticatedUser user = new AuthenticatedUser(1L, orgId, "operator", Set.of("ORG_ADMIN"),
            Boolean.FALSE, "admin", null, null, null, Map.of(), null, null);
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }
}
