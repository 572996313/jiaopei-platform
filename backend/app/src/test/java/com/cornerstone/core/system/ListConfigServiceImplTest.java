package com.cornerstone.core.system;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.system.domain.SystemMenuEntity;
import com.cornerstone.core.system.domain.entity.ListConfigEntity;
import com.cornerstone.core.system.dto.ListConfigCreateRequest;
import com.cornerstone.core.system.dto.ListConfigMenuCountsView;
import com.cornerstone.core.system.dto.ListConfigPageQuery;
import com.cornerstone.core.system.dto.ListConfigReferenceView;
import com.cornerstone.core.system.dto.ListConfigOptionView;
import com.cornerstone.core.system.dto.ListConfigUpdateRequest;
import com.cornerstone.core.system.dto.ListConfigView;
import com.cornerstone.core.system.mapper.ListConfigMapper;
import com.cornerstone.core.system.mapper.SystemFeatureMapper;
import com.cornerstone.core.system.mapper.SystemMenuMapper;
import com.cornerstone.core.system.service.impl.ListConfigServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Collection;
import java.util.List;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 列表配置保存时的页面壳校验。
 *
 * <p>selectable 必须是 JSON 布尔值:写成 "true" / 1 时前端会解析成关闭,
 * 属于"配了却不生效"的静默错误,所以在保存阶段直接拒绝。</p>
 */
class ListConfigServiceImplTest {

    /** 单独跑本测试时没有 Spring 上下文，lambda 列名缓存要手动初始化，否则构建 Wrapper 直接抛错 */
    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
            ListConfigEntity.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
            SystemMenuEntity.class);
    }

    @Test
    void createConfigRejectsNonBooleanSelectable() {
        ListConfigServiceImpl service = new ListConfigServiceImpl(
            mock(ListConfigMapper.class), mock(SystemMenuMapper.class),
            mock(SystemFeatureMapper.class), new ObjectMapper());

        ListConfigCreateRequest request = new ListConfigCreateRequest(
            "test-selectable",
            "多选开关测试",
            null,
            "/system/test/page",
            20,
            "[{\"prop\":\"id\",\"label\":\"ID\"}]",
            "[]",
            null,
            null,
            "{\"selectable\":\"yes\"}",
            null,
            null,
            "active",
            null);

        BusinessException exception =
            assertThrows(BusinessException.class, () -> service.createConfig(request));
        assertTrue(exception.getMessage().contains("selectable"),
            "报错应指出 selectable 类型不对,实际:" + exception.getMessage());
    }

    @Test
    void createConfigRejectsNonStringDialogFormKey() {
        ListConfigServiceImpl service = new ListConfigServiceImpl(
            mock(ListConfigMapper.class), mock(SystemMenuMapper.class),
            mock(SystemFeatureMapper.class), new ObjectMapper());

        ListConfigCreateRequest request = new ListConfigCreateRequest(
            "test-dialog-key",
            "弹窗表单键测试",
            null,
            "/system/test/page",
            20,
            "[{\"prop\":\"id\",\"label\":\"ID\"}]",
            "[]",
            null,
            null,
            null,
            "{\"formKey\":123}",
            null,
            "active",
            null);

        BusinessException exception =
            assertThrows(BusinessException.class, () -> service.createConfig(request));
        assertTrue(exception.getMessage().contains("formKey"),
            "报错应指出 dialog_json.formKey 类型不对,实际:" + exception.getMessage());
    }

    @Test
    void createConfigRejectsUnknownActionType() {
        ListConfigServiceImpl service = new ListConfigServiceImpl(
            mock(ListConfigMapper.class), mock(SystemMenuMapper.class),
            mock(SystemFeatureMapper.class), new ObjectMapper());

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service.createConfig(actionRequest(
                "[{\"action\":\"config-create\",\"label\":\"新增\",\"position\":\"toolbar\",\"actionType\":\"unknown\"}]")));
        assertTrue(exception.getMessage().contains("actionType"),
            "报错应指出 actionType 不支持,实际:" + exception.getMessage());
    }

    @Test
    void createConfigRejectsRetiredActionTypes() {
        // reset-password / assign-roles 本来就没有内置实现，已从枚举里移除，
        // 业务动作统一用 custom；旧值若还能存进来，前端会落进 switch 的 default 变成哑按钮。
        ListConfigServiceImpl service = new ListConfigServiceImpl(
            mock(ListConfigMapper.class), mock(SystemMenuMapper.class),
            mock(SystemFeatureMapper.class), new ObjectMapper());

        for (String retired : java.util.List.of("reset-password", "assign-roles")) {
            BusinessException exception = assertThrows(BusinessException.class,
                () -> service.createConfig(actionRequest(
                    "[{\"action\":\"user-action\",\"label\":\"操作\",\"position\":\"row\","
                        + "\"actionType\":\"" + retired + "\"}]")));
            assertTrue(exception.getMessage().contains("actionType"),
                "报错应指出 actionType 不支持，实际：" + exception.getMessage());
        }
    }

    @Test
    void createConfigRejectsInvalidActionSubmitMethod() {
        ListConfigServiceImpl service = new ListConfigServiceImpl(
            mock(ListConfigMapper.class), mock(SystemMenuMapper.class),
            mock(SystemFeatureMapper.class), new ObjectMapper());

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service.createConfig(actionRequest(
                "[{\"action\":\"config-create\",\"label\":\"新增\",\"position\":\"toolbar\","
                    + "\"actionType\":\"create\",\"submit\":{\"api\":\"/system/config\",\"method\":\"PATCH\"}}]")));
        assertTrue(exception.getMessage().contains("method"),
            "报错应指出 submit.method 不支持,实际:" + exception.getMessage());
    }

    @Test
    void createConfigRejectsUnsafeActionSubmitApi() {
        ListConfigServiceImpl service = new ListConfigServiceImpl(
            mock(ListConfigMapper.class), mock(SystemMenuMapper.class),
            mock(SystemFeatureMapper.class), new ObjectMapper());

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service.createConfig(actionRequest(
                "[{\"action\":\"config-create\",\"label\":\"新增\",\"position\":\"toolbar\","
                    + "\"actionType\":\"create\",\"submit\":{\"api\":\"../system/config\"}}]")));
        assertTrue(exception.getMessage().contains("submit.api"),
            "报错应指出 submit.api 不是站内相对路径,实际:" + exception.getMessage());
    }

    @Test
    void createConfigRejectsUnsafeActionDetailApi() {
        ListConfigServiceImpl service = new ListConfigServiceImpl(
            mock(ListConfigMapper.class), mock(SystemMenuMapper.class),
            mock(SystemFeatureMapper.class), new ObjectMapper());

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service.createConfig(actionRequest(
                "[{\"action\":\"config-edit\",\"label\":\"编辑\",\"position\":\"row\","
                    + "\"actionType\":\"edit\",\"detail\":{\"api\":\"../system/config/{id}\"}}]")));
        assertTrue(exception.getMessage().contains("detail.api"),
            "报错应指出 detail.api 不是站内相对路径,实际:" + exception.getMessage());
    }

    @Test
    void createConfigRejectsMissingActionDetailApi() {
        ListConfigServiceImpl service = new ListConfigServiceImpl(
            mock(ListConfigMapper.class), mock(SystemMenuMapper.class),
            mock(SystemFeatureMapper.class), new ObjectMapper());

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service.createConfig(actionRequest(
                "[{\"action\":\"config-edit\",\"label\":\"编辑\",\"position\":\"row\","
                    + "\"actionType\":\"edit\",\"detail\":{}}]")));
        assertTrue(exception.getMessage().contains("detail.api"),
            "报错应指出 detail.api 必填,实际:" + exception.getMessage());
    }

    @Test
    void createConfigRejectsUnsupportedStatusMethod() {
        ListConfigServiceImpl service = new ListConfigServiceImpl(
            mock(ListConfigMapper.class), mock(SystemMenuMapper.class),
            mock(SystemFeatureMapper.class), new ObjectMapper());

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service.createConfig(crudRequest(
                "{\"api\":{\"base\":\"/system/test\",\"status\":{\"path\":\"/{id}/status\","
                    + "\"method\":\"PATCH\"}}}")));
        assertTrue(exception.getMessage().contains("method"),
            "报错应指出 status.method 不支持,实际:" + exception.getMessage());
    }

    @Test
    void createConfigRejectsUnsafeStatusPath() {
        ListConfigServiceImpl service = new ListConfigServiceImpl(
            mock(ListConfigMapper.class), mock(SystemMenuMapper.class),
            mock(SystemFeatureMapper.class), new ObjectMapper());

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service.createConfig(crudRequest(
                "{\"api\":{\"base\":\"/system/test\",\"status\":{\"path\":\"../status\"}}}")));
        assertTrue(exception.getMessage().contains("status.path"),
            "报错应指出 status.path 不是站内相对路径,实际:" + exception.getMessage());
    }

    @Test
    void createConfigRejectsBlankStatusField() {
        ListConfigServiceImpl service = new ListConfigServiceImpl(
            mock(ListConfigMapper.class), mock(SystemMenuMapper.class),
            mock(SystemFeatureMapper.class), new ObjectMapper());

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service.createConfig(crudRequest(
                "{\"api\":{\"base\":\"/system/test\",\"status\":{\"field\":\"\"}}}")));
        assertTrue(exception.getMessage().contains("status.field"),
            "报错应指出 status.field 不能为空,实际:" + exception.getMessage());
    }

    /** 构造只关心 crudJson 的创建请求,其余字段给最小合法值 */
    private ListConfigCreateRequest crudRequest(String crudJson) {
        return new ListConfigCreateRequest(
            "test-crud",
            "CRUD 配置测试",
            null,
            "/system/test/page",
            20,
            "[{\"prop\":\"id\",\"label\":\"ID\"}]",
            "[]",
            null,
            null,
            null,
            null,
            crudJson,
            "active",
            null);
    }

    @Test
    void createConfigRejectsNonBooleanTree() {
        ListConfigServiceImpl service = new ListConfigServiceImpl(
            mock(ListConfigMapper.class), mock(SystemMenuMapper.class),
            mock(SystemFeatureMapper.class), new ObjectMapper());

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service.createConfig(pageRequest("{\"tree\":\"yes\"}")));
        assertTrue(exception.getMessage().contains("tree"),
            "报错应指出 tree 类型不对,实际:" + exception.getMessage());
    }

    @Test
    void createConfigRejectsTreeWithoutPagedFalse() {
        // 树表固定全量取数,配了 tree 却仍走分页会让前端解析不了嵌套 children
        ListConfigServiceImpl service = new ListConfigServiceImpl(
            mock(ListConfigMapper.class), mock(SystemMenuMapper.class),
            mock(SystemFeatureMapper.class), new ObjectMapper());

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service.createConfig(pageRequest("{\"tree\":true}")));
        assertTrue(exception.getMessage().contains("paged"),
            "报错应指出 tree=true 必须 paged=false,实际:" + exception.getMessage());
    }

    @Test
    void createConfigRejectsInvalidSelectionMode() {
        ListConfigServiceImpl service = new ListConfigServiceImpl(
            mock(ListConfigMapper.class), mock(SystemMenuMapper.class),
            mock(SystemFeatureMapper.class), new ObjectMapper());

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service.createConfig(actionRequest(
                "[{\"action\":\"org-create-child\",\"label\":\"新增下级\",\"position\":\"toolbar\","
                    + "\"actionType\":\"create\",\"selectionMode\":\"many\"}]")));
        assertTrue(exception.getMessage().contains("selectionMode"),
            "报错应指出 selectionMode 不支持,实际:" + exception.getMessage());
    }

    @Test
    void createConfigRejectsBlankSeedFromSelection() {
        ListConfigServiceImpl service = new ListConfigServiceImpl(
            mock(ListConfigMapper.class), mock(SystemMenuMapper.class),
            mock(SystemFeatureMapper.class), new ObjectMapper());

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service.createConfig(actionRequest(
                "[{\"action\":\"org-create-child\",\"label\":\"新增下级\",\"position\":\"toolbar\","
                    + "\"actionType\":\"create\",\"seedFromSelection\":{\"parentId\":\"\"}}]")));
        assertTrue(exception.getMessage().contains("seedFromSelection"),
            "报错应指出 seedFromSelection 的值不能为空,实际:" + exception.getMessage());
    }

    @Test
    void createConfigRejectsGroupLabelWithoutGroup() {
        ListConfigServiceImpl service = new ListConfigServiceImpl(
            mock(ListConfigMapper.class), mock(SystemMenuMapper.class),
            mock(SystemFeatureMapper.class), new ObjectMapper());

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service.createConfig(actionRequest(
                "[{\"action\":\"org-export\",\"label\":\"导出\",\"position\":\"toolbar\","
                    + "\"groupLabel\":\"业务\"}]")));
        assertTrue(exception.getMessage().contains("groupLabel"),
            "报错应指出配置 groupLabel 前必须配置 group,实际:" + exception.getMessage());
    }

    @Test
    void createConfigRejectsGroupLabelOnReservedGroup() {
        ListConfigServiceImpl service = new ListConfigServiceImpl(
            mock(ListConfigMapper.class), mock(SystemMenuMapper.class),
            mock(SystemFeatureMapper.class), new ObjectMapper());

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service.createConfig(actionRequest(
                "[{\"action\":\"org-create-root\",\"label\":\"新增顶级组织\",\"position\":\"toolbar\","
                    + "\"group\":\"primary\",\"groupLabel\":\"主操作\"}]")));
        assertTrue(exception.getMessage().contains("groupLabel"),
            "报错应指出 primary/inline 不需要 groupLabel,实际:" + exception.getMessage());
    }

    @Test
    void createConfigRejectsInconsistentGroupLabels() {
        ListConfigServiceImpl service = new ListConfigServiceImpl(
            mock(ListConfigMapper.class), mock(SystemMenuMapper.class),
            mock(SystemFeatureMapper.class), new ObjectMapper());

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service.createConfig(actionRequest(
                "[{\"action\":\"org-a\",\"label\":\"动作A\",\"position\":\"toolbar\","
                    + "\"group\":\"business\",\"groupLabel\":\"业务\"},"
                    + "{\"action\":\"org-b\",\"label\":\"动作B\",\"position\":\"toolbar\","
                    + "\"group\":\"business\",\"groupLabel\":\"教师\"}]")));
        assertTrue(exception.getMessage().contains("groupLabel"),
            "报错应指出同组 groupLabel 必须一致,实际:" + exception.getMessage());
    }

    @Test
    void createConfigAcceptsToolbarGroups() {
        ListConfigMapper mapper = mock(ListConfigMapper.class);
        when(mapper.selectCount(any())).thenReturn(0L);
        ListConfigServiceImpl service = service(mapper, mock(SystemMenuMapper.class));

        ListConfigView view = service.createConfig(actionRequest(
            "[{\"action\":\"org-create-root\",\"label\":\"新增顶级组织\",\"position\":\"toolbar\","
                + "\"group\":\"primary\",\"buttonType\":\"primary\"},"
                + "{\"action\":\"org-edit\",\"label\":\"编辑\",\"position\":\"toolbar\","
                + "\"group\":\"inline\"},"
                + "{\"action\":\"org-export\",\"label\":\"导出\",\"position\":\"toolbar\","
                + "\"group\":\"business\",\"groupLabel\":\"业务\"},"
                + "{\"action\":\"org-more\",\"label\":\"更多动作\",\"position\":\"toolbar\","
                + "\"group\":\"more\"}]"));

        assertTrue(view.actionsJson().contains("\"group\":\"primary\""));
        assertTrue(view.actionsJson().contains("\"groupLabel\":\"业务\""));
    }

    /* ---------------- 通用查询元数据 ---------------- */

    @Test
    void createConfigPersistsNormalizedGenericQueryMetadata() {
        ListConfigMapper mapper = mock(ListConfigMapper.class);
        when(mapper.selectCount(any())).thenReturn(0L);
        ListConfigServiceImpl service = service(mapper, mock(SystemMenuMapper.class));
        ListConfigCreateRequest request = genericRequest(" jp_campus ", " jp_campus ",
            "{\"fixedFilters\":[{\"type\":\"ORG_SCOPE\",\"subject\":\"校区\"}]}");

        ListConfigView view = service.createConfig(request);

        ArgumentCaptor<ListConfigEntity> captor = ArgumentCaptor.forClass(ListConfigEntity.class);
        verify(mapper).insert(captor.capture());
        assertEquals("jp_campus", captor.getValue().getQueryTable());
        assertEquals("jp_campus", captor.getValue().getDataScopeResourceKey());
        assertTrue(captor.getValue().getQueryMetaJson().contains("ORG_SCOPE"));
        assertEquals("jp_campus", view.queryTable());
    }

    @Test
    void createConfigRejectsGenericQueryTableWithOrdinaryEndpoint() {
        ListConfigServiceImpl service = service(mock(ListConfigMapper.class), mock(SystemMenuMapper.class));
        ListConfigCreateRequest request = new ListConfigCreateRequest(
            "test-generic", "通用查询", null, "/system/test/page", "jp_campus", null, null,
            20, "[{\"prop\":\"id\",\"label\":\"ID\"}]", "[]", null, null, null, null, null,
            "active", null);

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service.createConfig(request));
        assertTrue(exception.getMessage().contains("接口路径必须是"),
            "通用查询表的接口路径必须指向 /system/lists/{resourceCode}，实际：" + exception.getMessage());
    }

    @Test
    void createConfigRejectsIllegalIdentifierAndInvalidQueryMeta() {
        ListConfigServiceImpl service = service(mock(ListConfigMapper.class), mock(SystemMenuMapper.class));

        BusinessException badTable = assertThrows(BusinessException.class,
            () -> service.createConfig(genericRequest("jp campus", null, null)));
        assertTrue(badTable.getMessage().contains("queryTable 仅支持小写字母"),
            "表名不允许空格等 SQL 片段，实际：" + badTable.getMessage());

        BusinessException badMeta = assertThrows(BusinessException.class,
            () -> service.createConfig(genericRequest("jp_campus", null,
                "{\"fixedFilters\":[{\"type\":\"UNKNOWN\"}]}")));
        assertTrue(badMeta.getMessage().contains("fixedFilters[0].type"),
            "非法固定过滤应在保存时拒绝，实际：" + badMeta.getMessage());

        BusinessException scopeWithoutTable = assertThrows(BusinessException.class,
            () -> service.createConfig(genericRequest("", "jp_campus", null)));
        assertTrue(scopeWithoutTable.getMessage().contains("必须同时配置通用查询表"),
            "只配数据范围资源键不配查询表应拒绝，实际：" + scopeWithoutTable.getMessage());
    }

    @Test
    void updateConfigPreservesGenericMetadataWhenFieldsAreNull() {
        ListConfigMapper mapper = mock(ListConfigMapper.class);
        ListConfigEntity existing = genericEntity();
        when(mapper.selectById(5L)).thenReturn(existing);
        ListConfigServiceImpl service = service(mapper, mock(SystemMenuMapper.class));
        ListConfigUpdateRequest request = new ListConfigUpdateRequest(
            "改名后的列表", null, "/system/lists/test-generic/page",
            20, "[{\"prop\":\"id\",\"label\":\"ID\"}]", "[]", null, null, null, null, null,
            "active", null);

        ListConfigView view = service.updateConfig(5L, request);

        assertEquals("jp_campus", existing.getQueryTable());
        assertEquals("jp_campus", existing.getDataScopeResourceKey());
        assertEquals("{\"fixedFilters\":[{\"type\":\"ORG_SCOPE\"}]}", existing.getQueryMetaJson());
        assertEquals("改名后的列表", view.resourceName());
        verify(mapper).updateById(existing);
    }

    @Test
    void updateConfigClearsGenericMetadataWithBlankStrings() {
        ListConfigMapper mapper = mock(ListConfigMapper.class);
        ListConfigEntity existing = genericEntity();
        when(mapper.selectById(5L)).thenReturn(existing);
        ListConfigServiceImpl service = service(mapper, mock(SystemMenuMapper.class));
        ListConfigUpdateRequest request = new ListConfigUpdateRequest(
            "退回普通列表", null, "/system/test/page", "", "", "",
            20, "[{\"prop\":\"id\",\"label\":\"ID\"}]", "[]", null, null, null, null, null,
            "active", null);

        service.updateConfig(5L, request);

        assertEquals(null, existing.getQueryTable());
        assertEquals(null, existing.getDataScopeResourceKey());
        assertEquals(null, existing.getQueryMetaJson());
    }

    private ListConfigCreateRequest genericRequest(String queryTable, String dataScopeResourceKey,
                                                   String queryMetaJson) {
        return new ListConfigCreateRequest(
            "test-generic", "通用查询测试", null, "/system/lists/test-generic/list",
            queryTable, dataScopeResourceKey, queryMetaJson,
            20, "[{\"prop\":\"id\",\"label\":\"ID\"}]", "[]", null, null, null, null, null,
            "active", null);
    }

    private ListConfigEntity genericEntity() {
        ListConfigEntity entity = new ListConfigEntity();
        entity.setId(5L);
        entity.setResourceCode("test-generic");
        entity.setResourceName("通用查询测试");
        entity.setEndpoint("/system/lists/test-generic/page");
        entity.setQueryTable("jp_campus");
        entity.setDataScopeResourceKey("jp_campus");
        entity.setQueryMetaJson("{\"fixedFilters\":[{\"type\":\"ORG_SCOPE\"}]}");
        return entity;
    }

    /* ---------------- 管理页分页查询 ---------------- */

    @Test
    void pageConfigsExpandsCatalogToDescendantPages() {
        ListConfigMapper listConfigMapper = mock(ListConfigMapper.class);
        SystemMenuMapper systemMenuMapper = mock(SystemMenuMapper.class);
        when(systemMenuMapper.selectList(any())).thenReturn(List.of(
            menuNode(1L, null, "system", "系统设置", "catalog"),
            menuNode(2L, 1L, "system-users", "用户管理", "menu"),
            menuNode(3L, 1L, "system-dicts", "字典管理", "menu"),
            menuNode(4L, null, "education", "教务", "catalog"),
            menuNode(5L, 4L, "education-students", "学员", "menu")));
        stubEmptyPage(listConfigMapper);

        ListConfigPageQuery query = new ListConfigPageQuery();
        query.setMenuCode("system");
        service(listConfigMapper, systemMenuMapper).pageConfigs(query);

        QueryWrapper<ListConfigEntity> wrapper = capturedWrapper(listConfigMapper);
        assertTrue(wrapper.getSqlSegment().contains("menu_code IN"),
            "目录节点应展开成 menu_code IN 条件,实际:" + wrapper.getSqlSegment());
        Collection<Object> params = wrapper.getParamNameValuePairs().values();
        assertTrue(params.contains("system-users") && params.contains("system-dicts"),
            "目录下两个页面都应进 IN 参数,实际:" + params);
        assertFalse(params.contains("education-students"),
            "别的目录下的页面不能进 IN 参数,实际:" + params);
    }

    @Test
    void pageConfigsTreatsDeletedMenuAsUnlinked() {
        ListConfigMapper listConfigMapper = mock(ListConfigMapper.class);
        SystemMenuMapper systemMenuMapper = mock(SystemMenuMapper.class);
        when(systemMenuMapper.selectList(any())).thenReturn(List.of(
            menuNode(1L, null, "system", "系统设置", "catalog"),
            menuNode(2L, 1L, "system-users", "用户管理", "menu")));
        stubEmptyPage(listConfigMapper);

        ListConfigPageQuery query = new ListConfigPageQuery();
        query.setUnlinked(true);
        service(listConfigMapper, systemMenuMapper).pageConfigs(query);

        QueryWrapper<ListConfigEntity> wrapper = capturedWrapper(listConfigMapper);
        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("menu_code IS NULL"), "未挂菜单要包含 menu_code 为空,实际:" + sql);
        assertTrue(sql.contains("NOT IN"), "挂到已删除菜单的配置也要算未挂菜单,实际:" + sql);
    }

    @Test
    void pageConfigsSearchesKeywordAcrossDeclaredFields() {
        ListConfigMapper listConfigMapper = mock(ListConfigMapper.class);
        SystemMenuMapper systemMenuMapper = mock(SystemMenuMapper.class);
        stubEmptyPage(listConfigMapper);

        ListConfigPageQuery query = new ListConfigPageQuery();
        query.setKeyword("用户");
        service(listConfigMapper, systemMenuMapper).pageConfigs(query);

        String sql = capturedWrapper(listConfigMapper).getSqlSegment();
        assertTrue(sql.contains("resource_code LIKE") && sql.contains("resource_name LIKE"),
            "关键字应匹配实体 keyword=true 的字段,实际:" + sql);
    }

    @Test
    void pageConfigsRejectsUnknownSortField() {
        ListConfigServiceImpl service = service(mock(ListConfigMapper.class), mock(SystemMenuMapper.class));
        ListConfigPageQuery query = new ListConfigPageQuery();
        query.setSortField("notAColumn");

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service.pageConfigs(query));
        assertTrue(exception.getMessage().contains("不支持的排序字段"),
            "排序字段必须在实体 @QueryField 白名单内,实际:" + exception.getMessage());
    }

    @Test
    void menuConfigCountsClassifiesUnlinked() {
        ListConfigMapper listConfigMapper = mock(ListConfigMapper.class);
        SystemMenuMapper systemMenuMapper = mock(SystemMenuMapper.class);
        when(systemMenuMapper.selectList(any())).thenReturn(List.of(
            menuNode(1L, null, "system", "系统设置", "catalog"),
            menuNode(2L, 1L, "system-users", "用户管理", "menu")));
        when(listConfigMapper.selectList(any())).thenReturn(List.of(
            configRow("system-users"),
            configRow("gone-menu"),
            configRow(null),
            configRow(" ")));

        ListConfigMenuCountsView counts = service(listConfigMapper, systemMenuMapper).menuConfigCounts();

        assertEquals(1, counts.configCounts().get("system-users"));
        assertEquals(4, counts.total());
        // 挂到已删除菜单与未关联的都归"未挂菜单"
        assertEquals(3, counts.unlinkedTotal());
    }

    @Test
    void menuConfigCountsKeepsCatalogLinkedRowOutOfUnlinked() {
        // 历史脏数据:配置挂在目录编码上。归类树里目录节点不显示条数,
        // 但这类行与前端旧口径一致,不算"未挂菜单",避免两处口径打架。
        ListConfigMapper listConfigMapper = mock(ListConfigMapper.class);
        SystemMenuMapper systemMenuMapper = mock(SystemMenuMapper.class);
        when(systemMenuMapper.selectList(any())).thenReturn(List.of(
            menuNode(1L, null, "system", "系统设置", "catalog")));
        when(listConfigMapper.selectList(any())).thenReturn(List.of(configRow("system")));

        ListConfigMenuCountsView counts = service(listConfigMapper, systemMenuMapper).menuConfigCounts();

        assertEquals(1, counts.configCounts().get("system"));
        assertEquals(0, counts.unlinkedTotal());
    }

    private ListConfigServiceImpl service(ListConfigMapper listConfigMapper,
                                          SystemMenuMapper systemMenuMapper) {
        return new ListConfigServiceImpl(listConfigMapper, systemMenuMapper,
            mock(SystemFeatureMapper.class), new ObjectMapper());
    }

    /* ---------------- 引用方派生与左树引用契约 ---------------- */

    @Test
    void findReferencesMatchesPropValuesExactly() {
        SystemMenuMapper systemMenuMapper = mock(SystemMenuMapper.class);
        // LIKE 预筛会带出子串命中行,Java 侧按「值恰等于资源编码」精确匹配:
        // 部门管理经 treeResourceCode 命中、组织架构经 resourceCode 自引用命中,
        // 非法 JSON 与"前缀-编码-后缀"这类子串值都不得算引用
        when(systemMenuMapper.selectList(any())).thenReturn(List.of(
            menuWithProps(11L, "system-departments", "部门管理",
                "{\"resourceCode\":\"system-departments\",\"treeResourceCode\":\"system-organizations\"}"),
            menuWithProps(12L, "system-organizations", "组织架构",
                "{\"resourceCode\":\"system-organizations\"}"),
            menuWithProps(13L, "legacy", "历史页", "不是JSON"),
            menuWithProps(14L, "substring", "子串页", "{\"remark\":\"前缀-system-organizations-后缀\"}")));

        List<ListConfigReferenceView> references = service(
            mock(ListConfigMapper.class), systemMenuMapper).findReferences("system-organizations");

        assertEquals(2, references.size());
        assertEquals("system-departments", references.get(0).menuCode());
        assertEquals(List.of("treeResourceCode"), references.get(0).propKeys());
        assertEquals("system-organizations", references.get(1).menuCode());
        assertEquals(List.of("resourceCode"), references.get(1).propKeys());
    }

    @Test
    void findReferencesReturnsEmptyForBlankCode() {
        assertTrue(service(mock(ListConfigMapper.class), mock(SystemMenuMapper.class))
            .findReferences(" ").isEmpty());
    }

    @Test
    void createConfigRejectsPagedConfigReferencedAsTree() {
        SystemMenuMapper systemMenuMapper = mock(SystemMenuMapper.class);
        when(systemMenuMapper.selectList(any())).thenReturn(List.of(
            menuWithProps(11L, "system-departments", "部门管理",
                "{\"treeResourceCode\":\"test-page\"}")));
        ListConfigServiceImpl service = service(mock(ListConfigMapper.class), systemMenuMapper);

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service.createConfig(pageRequest("{\"paged\":true}")));
        assertTrue(exception.getMessage().contains("左树"),
            "被左树引用的配置不允许开分页,实际:" + exception.getMessage());
        assertTrue(exception.getMessage().contains("部门管理"),
            "报错应列出引用菜单,实际:" + exception.getMessage());
    }

    @Test
    void createConfigAcceptsFullListReferencedAsTree() {
        ListConfigMapper mapper = mock(ListConfigMapper.class);
        when(mapper.selectCount(any())).thenReturn(0L);
        SystemMenuMapper systemMenuMapper = mock(SystemMenuMapper.class);
        when(systemMenuMapper.selectList(any())).thenReturn(List.of(
            menuWithProps(11L, "system-departments", "部门管理",
                "{\"treeResourceCode\":\"test-page\"}")));

        ListConfigView view = service(mapper, systemMenuMapper)
            .createConfig(pageRequest("{\"paged\":false}"));

        assertEquals("{\"paged\":false}", view.pageJson());
    }

    @Test
    void updateConfigRejectsTurningPagedOnWhileReferencedAsTree() {
        ListConfigMapper mapper = mock(ListConfigMapper.class);
        SystemMenuMapper systemMenuMapper = mock(SystemMenuMapper.class);
        when(mapper.selectById(5L)).thenReturn(entityWithCode(5L, "test-page"));
        when(systemMenuMapper.selectList(any())).thenReturn(List.of(
            menuWithProps(11L, "system-departments", "部门管理",
                "{\"treeResourceCode\":\"test-page\"}")));
        ListConfigServiceImpl service = service(mapper, systemMenuMapper);
        ListConfigUpdateRequest request = new ListConfigUpdateRequest(
            "改名", null, "/system/test/page", 20,
            "[{\"prop\":\"id\",\"label\":\"ID\"}]", "[]", null, null,
            "{\"paged\":true}", null, null, "active", null);

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service.updateConfig(5L, request));
        assertTrue(exception.getMessage().contains("paged=false"),
            "左树引用方要求显式关闭分页,实际:" + exception.getMessage());
        verify(mapper, never()).updateById(any(ListConfigEntity.class));
    }

    @Test
    void updateConfigRejectsBlankPageShellWhileReferencedAsTree() {
        // page_json 清空后前端按默认分页渲染,对左树引用方同样是破坏
        ListConfigMapper mapper = mock(ListConfigMapper.class);
        SystemMenuMapper systemMenuMapper = mock(SystemMenuMapper.class);
        when(mapper.selectById(5L)).thenReturn(entityWithCode(5L, "test-page"));
        when(systemMenuMapper.selectList(any())).thenReturn(List.of(
            menuWithProps(11L, "system-departments", "部门管理",
                "{\"treeResourceCode\":\"test-page\"}")));
        ListConfigServiceImpl service = service(mapper, systemMenuMapper);
        ListConfigUpdateRequest request = new ListConfigUpdateRequest(
            "改名", null, "/system/test/page", 20,
            "[{\"prop\":\"id\",\"label\":\"ID\"}]", "[]", null, null,
            null, null, null, "active", null);

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service.updateConfig(5L, request));
        assertTrue(exception.getMessage().contains("左树"),
            "清空 page_json 也应被左树契约拦截,实际:" + exception.getMessage());
    }

    @Test
    void updateConfigAllowsFullListWhileReferencedAsTree() {
        ListConfigMapper mapper = mock(ListConfigMapper.class);
        SystemMenuMapper systemMenuMapper = mock(SystemMenuMapper.class);
        when(mapper.selectById(5L)).thenReturn(entityWithCode(5L, "test-page"));
        when(systemMenuMapper.selectList(any())).thenReturn(List.of(
            menuWithProps(11L, "system-departments", "部门管理",
                "{\"treeResourceCode\":\"test-page\"}")));
        ListConfigServiceImpl service = service(mapper, systemMenuMapper);
        ListConfigUpdateRequest request = new ListConfigUpdateRequest(
            "改名", null, "/system/test/page", 20,
            "[{\"prop\":\"id\",\"label\":\"ID\"}]", "[]", null, null,
            "{\"paged\":false}", null, null, "active", null);

        service.updateConfig(5L, request);

        verify(mapper).updateById(any(ListConfigEntity.class));
    }

    @Test
    void deleteConfigRejectsReferencedConfig() {
        ListConfigMapper mapper = mock(ListConfigMapper.class);
        SystemMenuMapper systemMenuMapper = mock(SystemMenuMapper.class);
        when(mapper.selectById(9L)).thenReturn(entityWithCode(9L, "system-organizations"));
        when(systemMenuMapper.selectList(any())).thenReturn(List.of(
            menuWithProps(11L, "system-departments", "部门管理",
                "{\"treeResourceCode\":\"system-organizations\"}")));

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service(mapper, systemMenuMapper).deleteConfig(9L));
        assertTrue(exception.getMessage().contains("不允许删除"),
            "被引用的配置不允许删除,实际:" + exception.getMessage());
        verify(mapper, never()).physicalDeleteById(any());
    }

    @Test
    void deleteConfigAllowsUnreferencedConfig() {
        ListConfigMapper mapper = mock(ListConfigMapper.class);
        SystemMenuMapper systemMenuMapper = mock(SystemMenuMapper.class);
        when(mapper.selectById(9L)).thenReturn(entityWithCode(9L, "no-ref"));
        when(systemMenuMapper.selectList(any())).thenReturn(List.of());

        service(mapper, systemMenuMapper).deleteConfig(9L);

        verify(mapper).physicalDeleteById(9L);
    }

    @Test
    void listOptionsExposesPagedFlagFromPageShell() {
        ListConfigMapper mapper = mock(ListConfigMapper.class);
        when(mapper.selectList(any())).thenReturn(List.of(
            configRowWithPage("a-full", "{\"paged\":false}"),
            configRowWithPage("a-paged", "{\"paged\":true}"),
            configRowWithPage("a-default", null),
            configRowWithPage("a-broken", "{oops")));

        List<ListConfigOptionView> options =
            service(mapper, mock(SystemMenuMapper.class)).listOptions();

        assertEquals(Boolean.FALSE, options.get(0).paged());
        assertEquals(Boolean.TRUE, options.get(1).paged());
        assertNull(options.get(2).paged());
        assertNull(options.get(3).paged());
    }

    /** 构造带 props_json 的页面菜单节点 */
    private SystemMenuEntity menuWithProps(Long id, String menuCode, String menuName,
                                           String propsJson) {
        SystemMenuEntity entity = menuNode(id, null, menuCode, menuName, "menu");
        entity.setPropsJson(propsJson);
        return entity;
    }

    private ListConfigEntity entityWithCode(Long id, String resourceCode) {
        ListConfigEntity entity = new ListConfigEntity();
        entity.setId(id);
        entity.setResourceCode(resourceCode);
        entity.setResourceName("配置" + id);
        entity.setEndpoint("/system/test/page");
        return entity;
    }

    private ListConfigEntity configRowWithPage(String resourceCode, String pageJson) {
        ListConfigEntity entity = new ListConfigEntity();
        entity.setResourceCode(resourceCode);
        entity.setResourceName(resourceCode + "-名称");
        entity.setPageJson(pageJson);
        return entity;
    }

    private void stubEmptyPage(ListConfigMapper listConfigMapper) {
        when(listConfigMapper.selectPage(any(), any())).thenAnswer(invocation -> {
            Page<ListConfigEntity> page = invocation.getArgument(0);
            page.setRecords(List.of());
            page.setTotal(0);
            return page;
        });
    }

    @SuppressWarnings("unchecked")
    private QueryWrapper<ListConfigEntity> capturedWrapper(ListConfigMapper listConfigMapper) {
        ArgumentCaptor<QueryWrapper<ListConfigEntity>> captor =
            ArgumentCaptor.forClass(QueryWrapper.class);
        verify(listConfigMapper).selectPage(any(), captor.capture());
        return captor.getValue();
    }

    private SystemMenuEntity menuNode(Long id, Long parentId, String menuCode, String menuName,
                                      String menuType) {
        SystemMenuEntity entity = new SystemMenuEntity();
        entity.setId(id);
        entity.setParentId(parentId);
        entity.setMenuCode(menuCode);
        entity.setMenuName(menuName);
        entity.setMenuType(menuType);
        entity.setPortal("admin");
        return entity;
    }

    private ListConfigEntity configRow(String menuCode) {
        ListConfigEntity entity = new ListConfigEntity();
        entity.setMenuCode(menuCode);
        return entity;
    }

    /** 构造只关心 pageJson 的创建请求,其余字段给最小合法值 */
    private ListConfigCreateRequest pageRequest(String pageJson) {
        return new ListConfigCreateRequest(
            "test-page",
            "页面壳配置测试",
            null,
            "/system/test/page",
            20,
            "[{\"prop\":\"id\",\"label\":\"ID\"}]",
            "[]",
            null,
            null,
            pageJson,
            null,
            null,
            "active",
            null);
    }

    /** 构造只关心 actionsJson 的创建请求,其余字段给最小合法值 */
    private ListConfigCreateRequest actionRequest(String actionsJson) {
        return new ListConfigCreateRequest(
            "test-actions",
            "按钮配置测试",
            null,
            "/system/test/page",
            20,
            "[{\"prop\":\"id\",\"label\":\"ID\"}]",
            "[]",
            actionsJson,
            null,
            null,
            null,
            null,
            "active",
            null);
    }
}
