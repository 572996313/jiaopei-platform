package com.cornerstone.core.system;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.auth.domain.RoleEntity;
import com.cornerstone.core.auth.mapper.RoleMapper;
import com.cornerstone.core.auth.service.AuthApplicationService;
import com.cornerstone.core.common.api.PageResult;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.system.domain.SystemMenuEntity;
import com.cornerstone.core.system.domain.SystemRoleMenuEntity;
import com.cornerstone.core.system.dto.MenuCreateRequest;
import com.cornerstone.core.system.dto.MenuPageQuery;
import com.cornerstone.core.system.dto.MenuView;
import com.cornerstone.core.system.dto.RoleAuthorizationView;
import com.cornerstone.core.system.dto.RoleMenuUpdateRequest;
import com.cornerstone.core.system.feature.FeatureGrantService;
import com.cornerstone.core.system.mapper.SystemMenuMapper;
import com.cornerstone.core.system.mapper.SystemRoleMenuMapper;
import com.cornerstone.core.system.service.RoleDataScopeService;
import com.cornerstone.core.system.service.impl.SystemMenuServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.mockito.ArgumentCaptor;

class SystemMenuServiceImplTest {

    /** 单独跑本测试时没有 Spring 上下文，lambda 列名缓存要手动初始化，否则构建 Wrapper 直接抛错 */
    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
            SystemMenuEntity.class);
    }

    @Test
    void updateRoleMenusUsesPhysicalDeleteBeforeInsert() {
        SystemMenuMapper menuMapper = mock(SystemMenuMapper.class);
        SystemRoleMenuMapper roleMenuMapper = mock(SystemRoleMenuMapper.class);
        RoleMapper roleMapper = mock(RoleMapper.class);
        AuthApplicationService authApplicationService = mock(AuthApplicationService.class);
        SystemMenuServiceImpl service = new SystemMenuServiceImpl(
            menuMapper, roleMenuMapper, roleMapper,
            mock(RoleDataScopeService.class), mock(FeatureGrantService.class), authApplicationServiceProvider(authApplicationService),
            new ObjectMapper());

        RoleEntity role = new RoleEntity();
        role.setId(1L);
        when(roleMapper.selectById(1L)).thenReturn(role);

        SystemMenuEntity menu = new SystemMenuEntity();
        menu.setId(2L);
        when(menuMapper.selectBatchIds(any(Collection.class))).thenReturn(List.of(menu));

        List<Long> result = service.updateRoleMenus(1L, new RoleMenuUpdateRequest(List.of(2L)));

        assertEquals(List.of(2L), result);
        verify(roleMenuMapper).physicalDeleteByRoleId(1L);
        verify(roleMenuMapper, times(1)).insert(any(SystemRoleMenuEntity.class));
        // 回归:改角色菜单授权后必须失效该角色持有用户的会话，否则收回的权限在令牌过期前继续可用
        verify(authApplicationService).invalidateUserSessionsByRole(1L);
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<AuthApplicationService> authApplicationServiceProvider(
        AuthApplicationService service) {
        ObjectProvider<AuthApplicationService> provider = mock(ObjectProvider.class);
        when(provider.getObject()).thenReturn(service);
        return provider;
    }

    @Test
    void updateRoleAuthorizationKeepsGrantsOutsideCatalog() {
        SystemMenuMapper menuMapper = mock(SystemMenuMapper.class);
        SystemRoleMenuMapper roleMenuMapper = mock(SystemRoleMenuMapper.class);
        RoleMapper roleMapper = mock(RoleMapper.class);
        AuthApplicationService authApplicationService = mock(AuthApplicationService.class);
        SystemMenuServiceImpl service = new SystemMenuServiceImpl(
            menuMapper, roleMenuMapper, roleMapper,
            mock(RoleDataScopeService.class), mock(FeatureGrantService.class), authApplicationServiceProvider(authApplicationService),
            new ObjectMapper());

        RoleEntity role = new RoleEntity();
        role.setId(1L);
        when(roleMapper.selectById(1L)).thenReturn(role);

        // 可授权目录 = 管理端页面(2);小程序节点 210 不在目录内
        SystemMenuEntity page = menu(2L, null, "business_page", 1);
        page.setPortal("admin");
        SystemMenuEntity miniapp = menu(210L, null, "parent_home", 3);
        miniapp.setPortal("parent");
        when(menuMapper.selectList(any(LambdaQueryWrapper.class)))
            .thenReturn(List.of(page, miniapp));
        when(roleMenuMapper.selectList(any(LambdaQueryWrapper.class)))
            .thenReturn(List.of(roleMenu(1L, 210L)));

        RoleAuthorizationView result = service.updateRoleAuthorization(
            1L, new RoleMenuUpdateRequest(List.of(2L)), 1L);

        // 界面看不到的目录外授权(210)必须原样保留
        assertEquals(Set.of(2L, 210L), Set.copyOf(result.menuIds()));
        ArgumentCaptor<SystemRoleMenuEntity> captor = ArgumentCaptor.forClass(SystemRoleMenuEntity.class);
        verify(roleMenuMapper, times(2)).insert(captor.capture());
        assertEquals(Set.of(2L, 210L), captor.getAllValues().stream()
            .map(SystemRoleMenuEntity::getMenuId)
            .collect(Collectors.toSet()));
        verify(authApplicationService).invalidateUserSessionsByRole(1L);
    }

    @Test
    void treeBuildsParentChildMenus() {
        SystemMenuMapper menuMapper = mock(SystemMenuMapper.class);
        SystemMenuServiceImpl service = new SystemMenuServiceImpl(
            menuMapper,
            mock(SystemRoleMenuMapper.class),
            mock(RoleMapper.class),
            mock(RoleDataScopeService.class), mock(FeatureGrantService.class),
            authApplicationServiceProvider(mock(AuthApplicationService.class)),
            new ObjectMapper()
        );
        SystemMenuEntity root = menu(1L, null, "root", 1);
        SystemMenuEntity child = menu(2L, 1L, "child", 2);
        when(menuMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(root, child));

        assertEquals(1, service.tree().size());
        assertEquals(1, service.tree().getFirst().children().size());
    }

    @Test
    void pageMenusExpandsCatalogScopeToDescendants() {
        SystemMenuMapper menuMapper = mock(SystemMenuMapper.class);
        SystemMenuServiceImpl service = newMenuService(menuMapper);
        SystemMenuEntity catalog = menu(1L, null, "system", 1);
        catalog.setMenuType("catalog");
        SystemMenuEntity page = menu(2L, 1L, "system_users", 2);
        SystemMenuEntity other = menu(3L, null, "other", 3);
        when(menuMapper.selectList(any(LambdaQueryWrapper.class)))
            .thenReturn(List.of(catalog, page, other));
        when(menuMapper.selectPage(any(), any())).thenAnswer(invocation -> {
            Page<SystemMenuEntity> requested = invocation.getArgument(0);
            requested.setRecords(List.of(catalog, page));
            requested.setTotal(2);
            return requested;
        });

        MenuPageQuery query = new MenuPageQuery();
        query.setMenuId(1L);
        PageResult<MenuView> result = service.pageMenus(query);

        assertEquals(2, result.total());
        assertEquals(List.of("system", "system_users"),
            result.records().stream().map(MenuView::menuCode).toList());
        LambdaQueryWrapper<SystemMenuEntity> wrapper = capturedWrapper(menuMapper);
        assertTrue(wrapper.getSqlSegment().contains("id IN"),
            "目录节点应展开成 id IN 条件,实际:" + wrapper.getSqlSegment());
        Collection<Object> params = wrapper.getParamNameValuePairs().values();
        // 目录自身要在列表里：用户已经点到了这个目录，编辑它不该再回上级找
        assertTrue(params.contains(1L) && params.contains(2L), "范围应含目录自身与后代页面");
        assertFalse(params.contains(3L), "范围外的节点不应进入查询");
    }

    @Test
    void pageMenusPageScopeMatchesOnlyItself() {
        SystemMenuMapper menuMapper = mock(SystemMenuMapper.class);
        SystemMenuServiceImpl service = newMenuService(menuMapper);
        SystemMenuEntity catalog = menu(1L, null, "system", 1);
        catalog.setMenuType("catalog");
        SystemMenuEntity page = menu(2L, 1L, "system_users", 2);
        when(menuMapper.selectList(any(LambdaQueryWrapper.class)))
            .thenReturn(List.of(catalog, page));
        when(menuMapper.selectPage(any(), any())).thenAnswer(invocation -> {
            Page<SystemMenuEntity> requested = invocation.getArgument(0);
            requested.setRecords(List.of(page));
            requested.setTotal(1);
            return requested;
        });

        MenuPageQuery query = new MenuPageQuery();
        query.setMenuId(2L);
        service.pageMenus(query);

        LambdaQueryWrapper<SystemMenuEntity> wrapper = capturedWrapper(menuMapper);
        assertTrue(wrapper.getSqlSegment().contains("id IN"),
            "页面节点应只查自身,实际:" + wrapper.getSqlSegment());
        assertEquals(List.of(2L), List.copyOf(wrapper.getParamNameValuePairs().values()),
            "页面节点只应匹配自身");
    }

    @Test
    void pageMenusWithoutScopePagesAllMenus() {
        SystemMenuMapper menuMapper = mock(SystemMenuMapper.class);
        SystemMenuServiceImpl service = newMenuService(menuMapper);
        SystemMenuEntity catalog = menu(1L, null, "system", 1);
        catalog.setMenuType("catalog");
        SystemMenuEntity page = menu(2L, 1L, "system_users", 2);
        when(menuMapper.selectList(any(LambdaQueryWrapper.class)))
            .thenReturn(List.of(catalog, page));
        when(menuMapper.selectPage(any(), any())).thenAnswer(invocation -> {
            Page<SystemMenuEntity> requested = invocation.getArgument(0);
            requested.setRecords(List.of(catalog, page));
            requested.setTotal(2);
            return requested;
        });

        PageResult<MenuView> result = service.pageMenus(new MenuPageQuery());

        assertEquals(2, result.total());
        LambdaQueryWrapper<SystemMenuEntity> wrapper = capturedWrapper(menuMapper);
        assertFalse(wrapper.getSqlSegment().contains("id IN"),
            "未选范围时不应附加范围条件,实际:" + wrapper.getSqlSegment());
        assertTrue(wrapper.getParamNameValuePairs().isEmpty(), "未选范围时不应附加范围条件");
    }

    @Test
    void pageMenusMissingScopeReturnsEmptyPage() {
        SystemMenuMapper menuMapper = mock(SystemMenuMapper.class);
        SystemMenuServiceImpl service = newMenuService(menuMapper);
        when(menuMapper.selectList(any(LambdaQueryWrapper.class)))
            .thenReturn(List.of(menu(1L, null, "root", 1)));

        MenuPageQuery query = new MenuPageQuery();
        query.setMenuId(999L);
        PageResult<MenuView> result = service.pageMenus(query);

        assertEquals(0, result.total());
        assertTrue(result.records().isEmpty());
        verify(menuMapper, never()).selectPage(any(), any());
    }

    @SuppressWarnings("unchecked")
    private LambdaQueryWrapper<SystemMenuEntity> capturedWrapper(SystemMenuMapper menuMapper) {
        ArgumentCaptor<Wrapper<SystemMenuEntity>> captor = ArgumentCaptor.forClass(Wrapper.class);
        verify(menuMapper).selectPage(any(), captor.capture());
        return (LambdaQueryWrapper<SystemMenuEntity>) captor.getValue();
    }

    @Test
    void createMenuRejectsRelativePagePath() {
        SystemMenuServiceImpl service = newMenuService(mock(SystemMenuMapper.class));

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service.createMenu(menuCreateRequest("system/demo", null, null)));

        assertTrue(exception.getMessage().contains("必须以 / 开头"));
    }

    @Test
    void createMenuRejectsPropsJsonThatIsNotObject() {
        SystemMenuServiceImpl service = newMenuService(mock(SystemMenuMapper.class));

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service.createMenu(menuCreateRequest("/demo", "configurable-list", "[]")));

        assertTrue(exception.getMessage().contains("JSON 对象"));
    }

    @Test
    void createMenuRejectsDuplicatedPagePath() {
        SystemMenuMapper menuMapper = mock(SystemMenuMapper.class);
        when(menuMapper.selectCount(any(LambdaQueryWrapper.class))).thenReturn(1L);
        SystemMenuServiceImpl service = newMenuService(menuMapper);

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service.createMenu(menuCreateRequest("/demo", "configurable-list", null)));

        assertTrue(exception.getMessage().contains("已被其他菜单使用"));
    }

    @Test
    void createMenuStoresPropsJson() {
        SystemMenuMapper menuMapper = mock(SystemMenuMapper.class);
        SystemMenuServiceImpl service = newMenuService(menuMapper);

        service.createMenu(menuCreateRequest("/demo", "configurable-list",
            "{\"resourceCode\":\"demo-list\"}"));

        ArgumentCaptor<SystemMenuEntity> captor = ArgumentCaptor.forClass(SystemMenuEntity.class);
        verify(menuMapper).insert(captor.capture());
        assertEquals("{\"resourceCode\":\"demo-list\"}", captor.getValue().getPropsJson());
    }

    private SystemMenuServiceImpl newMenuService(SystemMenuMapper menuMapper) {
        return new SystemMenuServiceImpl(
            menuMapper,
            mock(SystemRoleMenuMapper.class),
            mock(RoleMapper.class),
            mock(RoleDataScopeService.class), mock(FeatureGrantService.class),
            authApplicationServiceProvider(mock(AuthApplicationService.class)),
            new ObjectMapper());
    }

    private MenuCreateRequest menuCreateRequest(String path, String component, String propsJson) {
        // parentId, menuCode, menuName, menuType, path, component, propsJson, ...
        return new MenuCreateRequest(null, "demo_menu", "演示页面", "menu", path, component, propsJson,
            null, null, 0, true, "active", null);
    }

    @Test
    void currentUserMenusFiltersByPortal() {
        SystemMenuMapper menuMapper = mock(SystemMenuMapper.class);
        SystemRoleMenuMapper roleMenuMapper = mock(SystemRoleMenuMapper.class);
        RoleMapper roleMapper = mock(RoleMapper.class);
        SystemMenuServiceImpl service = new SystemMenuServiceImpl(
            menuMapper, roleMenuMapper, roleMapper,
            mock(RoleDataScopeService.class), mock(FeatureGrantService.class),
            authApplicationServiceProvider(mock(AuthApplicationService.class)),
            new ObjectMapper());

        // 家长端用户:角色 MINIAPP_PARENT → role id 102 → 已授权菜单 id 210
        RoleEntity role = new RoleEntity();
        role.setId(102L);
        role.setRoleCode("MINIAPP_PARENT");
        role.setStatus("active");
        when(roleMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(role));

        SystemRoleMenuEntity rel = new SystemRoleMenuEntity();
        rel.setRoleId(102L);
        rel.setMenuId(210L);
        when(roleMenuMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(rel));

        // mock 模拟"SQL 按 portal 过滤后的结果":只返回家长端菜单(SQL 层已按条件裁剪)
        SystemMenuEntity parentMenu = menu(210L, null, "parent_home", 1);
        parentMenu.setPortal("parent");
        when(menuMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(parentMenu));

        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
            new AuthenticatedUser(1L, 1L, "wx_p", Set.of("MINIAPP_PARENT"), false, "parent"),
            "token", Set.of()));

        var result = service.currentUserMenus();

        assertEquals(1, result.size());
        assertEquals("parent_home", result.getFirst().menuCode());
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private SystemRoleMenuEntity roleMenu(Long roleId, Long menuId) {
        SystemRoleMenuEntity relation = new SystemRoleMenuEntity();
        relation.setRoleId(roleId);
        relation.setMenuId(menuId);
        return relation;
    }

    private SystemMenuEntity menu(Long id, Long parentId, String code, int sortNo) {
        SystemMenuEntity menu = new SystemMenuEntity();
        menu.setId(id);
        menu.setParentId(parentId);
        menu.setMenuCode(code);
        menu.setMenuName(code);
        menu.setMenuType("menu");
        menu.setSortNo(sortNo);
        menu.setVisible(Boolean.TRUE);
        menu.setStatus("active");
        return menu;
    }
}
