package com.cornerstone.core.tenant;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.tenant.domain.InstitutionEntity;
import com.cornerstone.core.tenant.dto.InstitutionCreateRequest;
import com.cornerstone.core.tenant.dto.InstitutionUpdateRequest;
import com.cornerstone.core.tenant.mapper.InstitutionMapper;
import com.cornerstone.core.tenant.service.impl.InstitutionServiceImpl;
import com.cornerstone.core.tenant.service.support.InstitutionReferenceCounter;
import com.cornerstone.core.tenant.service.support.InstitutionReferenceCounter.InstitutionReferenceBlocker;
import com.cornerstone.support.CodeRuleTestSupport;
import java.util.List;
import java.util.Set;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InstitutionServiceImplTest {

    private final InstitutionMapper institutionMapper = mock(InstitutionMapper.class);
    private final InstitutionServiceImpl service = new InstitutionServiceImpl(institutionMapper, CodeRuleTestSupport.unconfiguredRules());
    private final InstitutionReferenceCounter referenceCounter = mock(InstitutionReferenceCounter.class);
    private final InstitutionServiceImpl deleteService = new InstitutionServiceImpl(
        institutionMapper, CodeRuleTestSupport.unconfiguredRules(), referenceCounter);

    @BeforeAll
    static void initMybatisTableInfo() {
        // 纯 Mockito 单测没有 MyBatis 容器，需手动初始化实体表信息，
        // 否则捕获的 LambdaQueryWrapper 在 getSqlSegment() 时找不到 lambda 缓存。
        TableInfoHelper.initTableInfo(
            new MapperBuilderAssistant(new MybatisConfiguration(), ""), InstitutionEntity.class);
    }

    @AfterEach
    void clearAuthContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void listInstitutionsReturnsAllForPlatformAdmin() {
        login(1L, Set.of("PLATFORM_ADMIN"));
        when(institutionMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of());

        service.listInstitutions();

        assertTrue(captureWrapper().getParamNameValuePairs().isEmpty(), "平台管理员不应附加机构条件");
    }

    @Test
    void listInstitutionsScopesToLoginInstitution() {
        login(7L, Set.of("INSTITUTION_ADMIN"));
        when(institutionMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of());

        service.listInstitutions();

        assertTrue(captureWrapper().getParamNameValuePairs().containsValue(7L),
            "普通账号应只查本机构");
    }

    @Test
    void listInstitutionsWithoutLoginDoesNotFilter() {
        when(institutionMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of());

        service.listInstitutions();

        assertTrue(captureWrapper().getParamNameValuePairs().isEmpty(), "无登录态不附加机构条件");
    }

    @Test
    void listInstitutionsReturnsEmptyWhenAccountHasNoInstitution() {
        login(null, Set.of("INSTITUTION_ADMIN"));

        assertTrue(service.listInstitutions().isEmpty());
        verify(institutionMapper, never()).selectList(any());
    }

    @Test
    void getInstitutionReturnsAnyNodeForPlatformAdmin() {
        login(1L, Set.of("PLATFORM_ADMIN"));
        InstitutionEntity target = institution(20L, 10L, "/10/20/", 2, 0);
        when(institutionMapper.selectById(20L)).thenReturn(target);

        InstitutionEntity detail = service.getInstitution(20L);

        assertEquals(20L, detail.getId());
    }

    @Test
    void getInstitutionAllowsOwnSubtreeForNormalAccount() {
        login(10L, Set.of("INSTITUTION_ADMIN"));
        InstitutionEntity self = institution(10L, null, "/10/", 1, 0);
        InstitutionEntity child = institution(20L, 10L, "/10/20/", 2, 0);
        when(institutionMapper.selectById(10L)).thenReturn(self);
        when(institutionMapper.selectById(20L)).thenReturn(child);

        assertEquals(20L, service.getInstitution(20L).getId());
    }

    @Test
    void getInstitutionRejectsOtherSubtreeForNormalAccount() {
        login(10L, Set.of("INSTITUTION_ADMIN"));
        InstitutionEntity self = institution(10L, null, "/10/", 1, 0);
        InstitutionEntity other = institution(30L, 99L, "/99/30/", 2, 0);
        when(institutionMapper.selectById(10L)).thenReturn(self);
        when(institutionMapper.selectById(30L)).thenReturn(other);

        assertThrows(BusinessException.class, () -> service.getInstitution(30L));
    }

    @Test
    void getInstitutionThrowsWhenMissing() {
        login(1L, Set.of("PLATFORM_ADMIN"));
        when(institutionMapper.selectById(404L)).thenReturn(null);

        assertThrows(BusinessException.class, () -> service.getInstitution(404L));
    }

    @Test
    void listInstitutionOptionsScopesToLoginInstitution() {
        login(7L, Set.of("INSTITUTION_ADMIN"));
        when(institutionMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of());

        service.listInstitutionOptions(null);

        assertTrue(captureWrapper().getParamNameValuePairs().containsValue(7L),
            "组织下拉选项应与机构列表同口径，只查本机构");
    }

    @Test
    void createInstitutionComputesPathAndLevelFromParent() {
        login(1L, Set.of("PLATFORM_ADMIN"));
        InstitutionEntity parent = institution(10L, null, "/10/", 1, 0);
        when(institutionMapper.selectById(10L)).thenReturn(parent);
        when(institutionMapper.selectCount(any(LambdaQueryWrapper.class))).thenReturn(0L);
        doAnswer(invocation -> {
            InstitutionEntity inserting = invocation.getArgument(0);
            inserting.setId(99L);
            return 1;
        }).when(institutionMapper).insert(any(InstitutionEntity.class));

        InstitutionEntity created = service.createInstitution(new InstitutionCreateRequest(
            "ORG99", "子组织", null, null, null, null, null, null, null, null, null, null, null,
            10L, "BRANCH", 5));

        assertEquals(10L, created.getParentId());
        assertEquals(2, created.getOrgLevel());
        assertEquals("/10/99/", created.getOrgPath());
        assertEquals("BRANCH", created.getOrgType());
        assertEquals(5, created.getSortNo());
        verify(institutionMapper).updateById(created);
    }

    @Test
    void updateInstitutionRejectsLegacyDraftStatus() {
        login(1L, Set.of("PLATFORM_ADMIN"));
        when(institutionMapper.selectById(10L)).thenReturn(institution(10L, null, "/10/", 1, 0));

        assertThrows(BusinessException.class, () -> service.updateInstitution(10L,
            new InstitutionUpdateRequest("组织10", null, null, "COMPANY", 0, "draft",
                null, null, null, null)));
    }

    @Test
    void updateInstitutionRejectsMovingUnderOwnDescendant() {
        login(1L, Set.of("PLATFORM_ADMIN"));
        InstitutionEntity node = institution(10L, null, "/10/", 1, 0);
        InstitutionEntity child = institution(11L, 10L, "/10/11/", 2, 0);
        when(institutionMapper.selectById(10L)).thenReturn(node);
        when(institutionMapper.selectById(11L)).thenReturn(child);

        assertThrows(BusinessException.class, () -> service.updateInstitution(10L,
            new InstitutionUpdateRequest("组织10", null, 11L, "COMPANY", 0, "active",
                null, null, null, null)));
    }

    @Test
    void listInstitutionTreeBuildsHierarchyForPlatformAdmin() {
        login(1L, Set.of("PLATFORM_ADMIN"));
        InstitutionEntity root = institution(10L, null, "/10/", 1, 0);
        InstitutionEntity child = institution(11L, 10L, "/10/11/", 2, 0);
        when(institutionMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(root, child));

        var tree = service.listInstitutionTree(null);

        assertEquals(1, tree.size());
        assertEquals(10L, tree.get(0).id());
        assertEquals(1, tree.get(0).children().size());
        assertEquals(11L, tree.get(0).children().get(0).id());
    }

    @Test
    void listInstitutionTreeKeywordKeepsMatchedNodeAndAncestors() {
        login(1L, Set.of("PLATFORM_ADMIN"));
        InstitutionEntity root = institution(10L, null, "/10/", 1, 0);
        InstitutionEntity child = institution(11L, 10L, "/10/11/", 2, 0);
        InstitutionEntity grandchild = institution(12L, 11L, "/10/11/12/", 3, 0);
        when(institutionMapper.selectList(any(LambdaQueryWrapper.class)))
            .thenReturn(List.of(root, child, grandchild));

        var tree = service.listInstitutionTree("组织12");

        // 只有 12 命中，但 10、11 作为祖先保留，层级不能断
        assertEquals(1, tree.size());
        assertEquals(10L, tree.get(0).id());
        assertEquals(11L, tree.get(0).children().get(0).id());
        assertEquals(12L, tree.get(0).children().get(0).children().get(0).id());

        assertTrue(service.listInstitutionTree("不存在").isEmpty());
    }

    @Test
    void deleteInstitutionRejectsNonPlatformAdmin() {
        login(1L, Set.of("INSTITUTION_ADMIN"));

        assertThrows(BusinessException.class, () -> deleteService.deleteInstitution(10L));
        verify(institutionMapper, never()).physicalDeleteById(any());
    }

    @Test
    void deleteInstitutionRejectsOwnOrganization() {
        login(10L, Set.of("PLATFORM_ADMIN"));
        when(institutionMapper.selectById(10L)).thenReturn(institution(10L, null, "/10/", 1, 0));

        assertThrows(BusinessException.class, () -> deleteService.deleteInstitution(10L));
        verify(institutionMapper, never()).physicalDeleteById(any());
    }

    @Test
    void deleteInstitutionRejectsWhenChildrenExist() {
        login(1L, Set.of("PLATFORM_ADMIN"));
        when(institutionMapper.selectById(10L)).thenReturn(institution(10L, null, "/10/", 1, 0));
        when(institutionMapper.selectCount(any(LambdaQueryWrapper.class))).thenReturn(2L);

        assertThrows(BusinessException.class, () -> deleteService.deleteInstitution(10L));
        verify(referenceCounter, never()).blockers(any());
        verify(institutionMapper, never()).physicalDeleteById(any());
    }

    @Test
    void deleteInstitutionRejectsWhenReferencedByBusinessTables() {
        login(1L, Set.of("PLATFORM_ADMIN"));
        when(institutionMapper.selectById(10L)).thenReturn(institution(10L, null, "/10/", 1, 0));
        when(institutionMapper.selectCount(any(LambdaQueryWrapper.class))).thenReturn(0L);
        when(referenceCounter.blockers(10L)).thenReturn(List.of(
            new InstitutionReferenceBlocker("jp_campus", "校区", 1L, 0L, true),
            new InstitutionReferenceBlocker("sys_user_account", "用户账号", 1L, 0L, true)));

        BusinessException exception = assertThrows(BusinessException.class,
            () -> deleteService.deleteInstitution(10L));

        assertTrue(exception.getMessage().contains("校区 1 条"));
        assertTrue(exception.getMessage().contains("用户账号 1 条"));
        verify(institutionMapper, never()).physicalDeleteById(any());
    }

    @Test
    void deleteInstitutionExplainsTombstoneOnlyBlockers() {
        login(1L, Set.of("PLATFORM_ADMIN"));
        when(institutionMapper.selectById(10L)).thenReturn(institution(10L, null, "/10/", 1, 0));
        when(institutionMapper.selectCount(any(LambdaQueryWrapper.class))).thenReturn(0L);
        when(referenceCounter.blockers(10L)).thenReturn(List.of(
            new InstitutionReferenceBlocker("jp_campus", "校区", 0L, 3L, true)));

        BusinessException exception = assertThrows(BusinessException.class,
            () -> deleteService.deleteInstitution(10L));

        assertTrue(exception.getMessage().contains("已逻辑删除"));
        assertTrue(exception.getMessage().contains("墓碑"));
        verify(institutionMapper, never()).physicalDeleteById(any());
    }

    @Test
    void deleteInstitutionRemovesUnreferencedLeafPhysically() {
        login(1L, Set.of("PLATFORM_ADMIN"));
        when(institutionMapper.selectById(10L)).thenReturn(institution(10L, null, "/10/", 1, 0));
        when(institutionMapper.selectCount(any(LambdaQueryWrapper.class))).thenReturn(0L);
        when(referenceCounter.blockers(10L)).thenReturn(List.of());
        when(institutionMapper.physicalDeleteById(10L)).thenReturn(1);

        deleteService.deleteInstitution(10L);

        verify(institutionMapper).physicalDeleteById(10L);
        verify(institutionMapper, never()).deleteById(anyLong());
    }

    private static InstitutionEntity institution(Long id, Long parentId, String path, int level, int sortNo) {
        InstitutionEntity entity = new InstitutionEntity();
        entity.setId(id);
        entity.setParentId(parentId);
        entity.setOrgPath(path);
        entity.setOrgLevel(level);
        entity.setSortNo(sortNo);
        entity.setOrgCode("ORG" + id);
        entity.setOrgName("组织" + id);
        return entity;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private LambdaQueryWrapper<InstitutionEntity> captureWrapper() {
        ArgumentCaptor<LambdaQueryWrapper> captor = ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(institutionMapper).selectList(captor.capture());
        LambdaQueryWrapper<InstitutionEntity> wrapper = captor.getValue();
        // 参数是懒生成的：getSqlSegment() 之后才会落进 paramNameValuePairs
        wrapper.getSqlSegment();
        return wrapper;
    }

    private void login(Long orgId, Set<String> roles) {
        AuthenticatedUser user = new AuthenticatedUser(
            1L, orgId, "admin", roles, false, "admin");
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(user, "token", Set.of()));
    }
}
