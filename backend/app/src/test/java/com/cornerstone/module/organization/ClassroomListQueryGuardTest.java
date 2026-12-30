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
import com.cornerstone.module.organization.domain.entity.ClassroomEntity;
import com.cornerstone.module.organization.mapper.CampusMapper;
import com.cornerstone.module.organization.service.support.ClassroomListQueryGuard;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

/**
 * 教室通用列表前置校验 hook：机构只认登录态，不传校区按本机构校区集合收窄，
 * 传别家校区 403，本机构没建校区返回空——与旧 listClassrooms 完全同口径。
 */
@ExtendWith(MockitoExtension.class)
class ClassroomListQueryGuardTest {

    @BeforeAll
    static void initEntityTableInfo() {
        // 单测环境没有 MyBatis 启动流程，手动注册实体元数据，QueryDefinition 才能解析出列名
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, ClassroomEntity.class);
        TableInfoHelper.initTableInfo(assistant, CampusEntity.class);
    }

    @Mock
    private CampusMapper campusMapper;

    private ClassroomListQueryGuard guard;

    @BeforeEach
    void setUp() {
        guard = new ClassroomListQueryGuard(campusMapper);
        authenticate(1L);
    }

    @AfterEach
    void clearSecurityContext() {
        // 登录态不清理会泄漏到同 JVM 的后续测试（如纯 Mockito 的服务校验测试）
        SecurityContextHolder.clearContext();
    }

    @Test
    void withoutCampusParamNarrowsToOwnInstitutionCampusIds() {
        when(campusMapper.selectList(org.mockito.ArgumentMatchers.any())).thenReturn(
            List.of(campus(1L), campus(2L)));
        QueryWrapper<Object> wrapper = new QueryWrapper<>();

        assertTrue(guard.apply(context(wrapper, Map.of())));

        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("campus_id IN"), sql);
        var values = wrapper.getParamNameValuePairs().values();
        assertTrue(values.contains(1L) && values.contains(2L), "应按本机构校区集合收窄：" + values);
    }

    @Test
    void institutionWithoutCampusReturnsEmptyWithoutQuerying() {
        when(campusMapper.selectList(org.mockito.ArgumentMatchers.any())).thenReturn(List.of());
        QueryWrapper<Object> wrapper = new QueryWrapper<>();

        // 本机构还没建校区就没有教室可列，也不该去查全库
        assertFalse(guard.apply(context(wrapper, Map.of())));
        assertEquals("", wrapper.getSqlSegment());
    }

    @Test
    void campusOfAnotherInstitutionIsRejected() {
        when(campusMapper.selectList(org.mockito.ArgumentMatchers.any())).thenReturn(List.of(campus(1L)));

        BusinessException error = assertThrows(BusinessException.class,
            () -> guard.apply(context(new QueryWrapper<>(), Map.of("campusId", "999"))));

        assertEquals(ResultCode.FORBIDDEN, error.getResultCode());
    }

    private CampusEntity campus(Long id) {
        CampusEntity campus = new CampusEntity();
        campus.setId(id);
        campus.setInstitutionId(1L);
        return campus;
    }

    private ListQueryContext context(QueryWrapper<Object> wrapper, Map<String, String> params) {
        QueryDefinition<Object> definition = cast(QueryDefinition.open(ClassroomEntity.class));
        return new ListQueryContext("organization-classrooms", null, definition, wrapper, params, null);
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
