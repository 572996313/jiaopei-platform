package com.cornerstone.core.system;

import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.system.domain.entity.FormConfigEntity;
import com.cornerstone.core.system.domain.entity.ListConfigEntity;
import com.cornerstone.core.system.dto.FormConfigCreateRequest;
import com.cornerstone.core.system.dto.FormConfigStatusRequest;
import com.cornerstone.core.system.dto.FormConfigUpdateRequest;
import com.cornerstone.core.system.dto.FormConfigView;
import com.cornerstone.core.system.mapper.FormConfigMapper;
import com.cornerstone.core.system.mapper.ListConfigMapper;
import com.cornerstone.core.system.service.impl.FormConfigServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 通用表单配置保存校验：重点拦“配置能存进去、运行时却打不开或打到站外”的静默错误。
 */
class FormConfigServiceImplTest {

    @Test
    void createAcceptsViewFormLikeOperLogDetail() {
        FormConfigMapper mapper = mock(FormConfigMapper.class);
        when(mapper.selectCount(any())).thenReturn(0L);
        FormConfigServiceImpl service = service(mapper);

        String config = """
            {
              "dataSource": {"type": "row"},
              "fields": [
                {"field": "operation", "label": "操作名称", "type": "text"},
                {"field": "createdAt", "label": "操作时间", "type": "datetime"},
                {"field": "params", "label": "请求参数", "type": "pre"}
              ]
            }
            """;

        FormConfigView view = service.createFormConfig(
            createRequest("view", config));

        assertEquals("test:form", view.formKey());
        assertEquals("view", view.mode());
    }

    @Test
    void createRejectsExternalApiPath() {
        FormConfigServiceImpl service = service(mock(FormConfigMapper.class));

        String config = """
            {
              "dataSource": {"type": "api", "api": "https://evil.example.com/students"},
              "fields": [{"field": "name", "label": "名称", "type": "text"}]
            }
            """;

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service.createFormConfig(createRequest("view", config)));
        assertTrue(exception.getMessage().contains("站内相对路径"),
            "报错应指出接口路径不合法，实际：" + exception.getMessage());
    }

    @Test
    void createRejectsEditFieldTypeOnViewForm() {
        FormConfigServiceImpl service = service(mock(FormConfigMapper.class));

        String config = """
            {
              "dataSource": {"type": "row"},
              "fields": [{"field": "name", "label": "名称", "type": "input"}]
            }
            """;

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service.createFormConfig(createRequest("view", config)));
        assertTrue(exception.getMessage().contains("控件类型不支持"),
            "报错应指出只读表单用了可编辑控件，实际：" + exception.getMessage());
    }

    @Test
    void updateRejectsStaleVersion() {
        FormConfigMapper mapper = mock(FormConfigMapper.class);
        FormConfigEntity existing = new FormConfigEntity();
        existing.setId(1L);
        existing.setFormKey("test:form");
        existing.setVersion(2);
        when(mapper.selectById(1L)).thenReturn(existing);
        FormConfigServiceImpl service = service(mapper);

        String config = """
            {
              "dataSource": {"type": "row"},
              "fields": [{"field": "name", "label": "名称", "type": "text"}]
            }
            """;

        FormConfigUpdateRequest request = new FormConfigUpdateRequest(
            "测试表单", null, null, "view", "drawer", config, null, null, "active", 0, null, 1);

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service.updateFormConfig(1L, request));
        assertTrue(exception.getMessage().contains("已被他人修改"),
            "报错应提示版本冲突，实际：" + exception.getMessage());
    }

    @Test
    void definitionsRejectOversizedKeyBatch() {
        FormConfigServiceImpl service = service(mock(FormConfigMapper.class));
        List<String> keys = IntStream.range(0, 101)
            .mapToObj(index -> "test:form" + index)
            .toList();

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service.getDefinitions(keys));
        assertTrue(exception.getMessage().contains("100"),
            "报错应说明单次加载上限，实际：" + exception.getMessage());
    }

    @Test
    void findsUsagesByExactFormKey() {
        FormConfigMapper mapper = mock(FormConfigMapper.class);
        when(mapper.selectById(5L)).thenReturn(formEntity(5L, "system-operlogs:detail"));
        ListConfigMapper listMapper = mock(ListConfigMapper.class);
        ListConfigEntity matching = listConfig(1009L, "system-operlogs", "操作日志",
            "[{\"action\":\"operlog-detail\",\"label\":\"详情\",\"position\":\"row\","
                + "\"actionType\":\"form\",\"formKey\":\"system-operlogs:detail\"}]");
        // 前缀相同的键不能被当成同一张表单
        ListConfigEntity similar = listConfig(1010L, "system-notice", "公告",
            "[{\"action\":\"notice-detail\",\"label\":\"详情\",\"position\":\"row\","
                + "\"actionType\":\"form\",\"formKey\":\"system-operlogs:detail-2\"}]");
        when(listMapper.selectList(any())).thenReturn(List.of(matching, similar));

        var usages = service(mapper, listMapper).findUsages(5L);

        assertEquals(1, usages.size());
        assertEquals("operlog-detail", usages.get(0).action());
        assertEquals("system-operlogs", usages.get(0).resourceCode());
    }

    @Test
    void createAcceptsCodeListActionForm() {
        FormConfigMapper mapper = mock(FormConfigMapper.class);
        when(mapper.selectCount(any())).thenReturn(0L);
        FormConfigServiceImpl service = service(mapper);

        String config = """
            {
              "title": "高级视图：历史预设权限码",
              "description": "仅供平台管理员清理遗留授权。",
              "submitText": "保存权限码",
              "dataSource": {"type": "row"},
              "fields": [
                {"field": "permissionCodes", "label": "历史预设权限码", "type": "code-list", "rows": 12}
              ],
              "submit": {
                "action": {
                  "api": "/system/roles/{id}",
                  "method": "PUT",
                  "path": {"id": "row.id"},
                  "payload": {"permissionCodes": "form.permissionCodes"}
                }
              }
            }
            """;

        FormConfigView view = service.createFormConfig(createRequest("action", config));

        assertEquals("action", view.mode());
    }

    @Test
    void createAcceptsDialogModeWithoutSubmit() {
        FormConfigMapper mapper = mock(FormConfigMapper.class);
        when(mapper.selectCount(any())).thenReturn(0L);
        FormConfigServiceImpl service = service(mapper);

        String config = """
            {
              "labelWidth": "auto",
              "gridColumns": 2,
              "fields": [
                {"field": "configKey", "label": "配置键", "type": "input", "required": true},
                {"field": "status", "label": "状态", "type": "dict-select", "dictType": "common_status"}
              ]
            }
            """;

        FormConfigView view = service.createFormConfig(createRequest("dialog", config));

        assertEquals("dialog", view.mode());
    }

    @Test
    void createAcceptsDialogSubmitPayload() {
        FormConfigMapper mapper = mock(FormConfigMapper.class);
        when(mapper.selectCount(any())).thenReturn(0L);
        FormConfigServiceImpl service = service(mapper);

        String config = """
            {
              "labelWidth": "auto",
              "gridColumns": 2,
              "fields": [
                {"field": "orgCode", "label": "组织编码", "type": "input"},
                {"field": "orgName", "label": "组织名称", "type": "input"}
              ],
              "submit": {
                "payload": {
                  "create": {
                    "fields": ["orgCode", "orgName"],
                    "trim": ["orgCode", "orgName"],
                    "emptyToNull": ["orgCode"]
                  },
                  "update": {
                    "fields": ["orgName"],
                    "trim": ["orgName"]
                  }
                }
              }
            }
            """;

        FormConfigView view = service.createFormConfig(createRequest("dialog", config));

        assertEquals("dialog", view.mode());
    }

    @Test
    void createRejectsDialogPayloadUnknownField() {
        FormConfigServiceImpl service = service(mock(FormConfigMapper.class));

        String config = """
            {
              "fields": [
                {"field": "orgName", "label": "组织名称", "type": "input"}
              ],
              "submit": {
                "payload": {
                  "create": {"fields": ["orgName", "orgCode"]}
                }
              }
            }
            """;

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service.createFormConfig(createRequest("dialog", config)));
        assertTrue(exception.getMessage().contains("不存在"),
            "报错应指出提交字段不在表单里，实际：" + exception.getMessage());
        assertTrue(exception.getMessage().contains("orgCode"),
            "报错应带上具体字段名，实际：" + exception.getMessage());
    }

    @Test
    void createRejectsDialogSubmitBranch() {
        FormConfigServiceImpl service = service(mock(FormConfigMapper.class));

        String config = """
            {
              "fields": [
                {"field": "orgName", "label": "组织名称", "type": "input"}
              ],
              "submit": {
                "create": {"api": "/organizations/institutions", "method": "POST"}
              }
            }
            """;

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service.createFormConfig(createRequest("dialog", config)));
        assertTrue(exception.getMessage().contains("只支持 payload"),
            "报错应说明 dialog 表单不能配提交分支，实际：" + exception.getMessage());
    }

    @Test
    void findsUsageByListDialogFormKey() {
        FormConfigMapper mapper = mock(FormConfigMapper.class);
        when(mapper.selectById(5L)).thenReturn(formEntity(5L, "system-configs:dialog"));
        ListConfigMapper listMapper = mock(ListConfigMapper.class);
        ListConfigEntity config = listConfig(3L, "system-configs", "系统参数", null);
        config.setDialogJson("{\"formKey\":\"system-configs:dialog\",\"width\":\"680px\"}");
        when(listMapper.selectList(any())).thenReturn(List.of(config));

        var usages = service(mapper, listMapper).findUsages(5L);

        assertEquals(1, usages.size());
        assertEquals("dialog", usages.get(0).action());
        assertEquals("新增/编辑弹窗", usages.get(0).actionLabel());
        assertEquals("system-configs", usages.get(0).resourceCode());
    }

    @Test
    void deleteRejectsReferencedForm() {
        FormConfigMapper mapper = mock(FormConfigMapper.class);
        when(mapper.selectById(5L)).thenReturn(formEntity(5L, "system-operlogs:detail"));
        ListConfigMapper listMapper = mock(ListConfigMapper.class);
        when(listMapper.selectList(any())).thenReturn(List.of(listConfig(1009L, "system-operlogs", "操作日志",
            "[{\"action\":\"operlog-detail\",\"label\":\"详情\",\"position\":\"row\","
                + "\"actionType\":\"form\",\"formKey\":\"system-operlogs:detail\"}]")));

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service(mapper, listMapper).deleteFormConfig(5L));

        assertTrue(exception.getMessage().contains("引用"),
            "报错应说明表单仍被引用，实际：" + exception.getMessage());
        verify(mapper, never()).physicalDeleteById(anyLong());
    }

    @Test
    void deleteRemovesUnreferencedForm() {
        FormConfigMapper mapper = mock(FormConfigMapper.class);
        when(mapper.selectById(5L)).thenReturn(formEntity(5L, "system-operlogs:detail"));
        ListConfigMapper listMapper = mock(ListConfigMapper.class);
        when(listMapper.selectList(any())).thenReturn(List.of());
        when(mapper.physicalDeleteById(5L)).thenReturn(1);

        service(mapper, listMapper).deleteFormConfig(5L);

        verify(mapper).physicalDeleteById(5L);
    }

    @Test
    void listAttachesMenuCodeFromListConfig() {
        FormConfigMapper mapper = mock(FormConfigMapper.class);
        FormConfigEntity linked = formEntity(1L, "system-users:dialog");
        linked.setResourceCode("system-users");
        FormConfigEntity crossResource = formEntity(2L, "system-operlogs:detail");
        when(mapper.selectList(any())).thenReturn(List.of(linked, crossResource));

        ListConfigMapper listMapper = mock(ListConfigMapper.class);
        ListConfigEntity config = listConfig(10L, "system-users", "用户管理", null);
        config.setMenuCode("system_users");
        when(listMapper.selectList(any())).thenReturn(List.of(config));

        List<FormConfigView> views = service(mapper, listMapper)
            .listFormConfigs(null, null, null, null);

        assertEquals(2, views.size());
        assertEquals("system_users", views.get(0).menuCode());
        // 跨资源表单没有列表配置可反查，落到「未关联」节点
        assertNull(views.get(1).menuCode());
    }

    @Test
    void statusUpdateRejectsStaleVersion() {
        FormConfigMapper mapper = mock(FormConfigMapper.class);
        FormConfigEntity existing = formEntity(9L, "test:form");
        existing.setVersion(3);
        existing.setStatus("active");
        when(mapper.selectById(9L)).thenReturn(existing);

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service(mapper).updateFormConfigStatus(9L, new FormConfigStatusRequest("disabled", 2)));

        assertTrue(exception.getMessage().contains("已被他人修改"),
            "报错应提示版本冲突，实际：" + exception.getMessage());
    }

    @Test
    void statusUpdateBumpsVersionWithoutRewritingConfig() {
        FormConfigMapper mapper = mock(FormConfigMapper.class);
        FormConfigEntity existing = formEntity(9L, "test:form");
        existing.setVersion(3);
        existing.setStatus("active");
        FormConfigEntity updated = formEntity(9L, "test:form");
        updated.setVersion(4);
        updated.setStatus("disabled");
        when(mapper.selectById(9L)).thenReturn(existing, updated);
        when(mapper.update(any(), any())).thenReturn(1);

        FormConfigView view = service(mapper).updateFormConfigStatus(
            9L, new FormConfigStatusRequest("disabled", 3));

        assertEquals("disabled", view.status());
        assertEquals(4, view.version());
    }

    private FormConfigServiceImpl service(FormConfigMapper mapper) {
        return service(mapper, mock(ListConfigMapper.class));
    }

    private FormConfigServiceImpl service(FormConfigMapper mapper, ListConfigMapper listMapper) {
        return new FormConfigServiceImpl(mapper, listMapper, new ObjectMapper());
    }

    private FormConfigEntity formEntity(Long id, String formKey) {
        FormConfigEntity entity = new FormConfigEntity();
        entity.setId(id);
        entity.setFormKey(formKey);
        entity.setFormName("测试表单");
        entity.setMode("view");
        entity.setContainer("dialog");
        entity.setStatus("active");
        entity.setVersion(0);
        return entity;
    }

    private ListConfigEntity listConfig(Long id, String resourceCode, String resourceName,
                                        String actionsJson) {
        ListConfigEntity entity = new ListConfigEntity();
        entity.setId(id);
        entity.setResourceCode(resourceCode);
        entity.setResourceName(resourceName);
        entity.setStatus("active");
        entity.setActionsJson(actionsJson);
        return entity;
    }

    private FormConfigCreateRequest createRequest(String mode, String configJson) {
        return new FormConfigCreateRequest(
            "test:form", "测试表单", null, null, mode, "dialog", configJson, null, null, "active", 0, null);
    }
}
