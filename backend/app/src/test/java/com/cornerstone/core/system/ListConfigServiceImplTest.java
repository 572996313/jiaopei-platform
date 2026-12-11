package com.cornerstone.core.system;

import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.system.dto.ListConfigCreateRequest;
import com.cornerstone.core.system.mapper.ListConfigMapper;
import com.cornerstone.core.system.mapper.SystemMenuMapper;
import com.cornerstone.core.system.service.impl.ListConfigServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/**
 * 列表配置保存时的页面壳校验。
 *
 * <p>selectable 必须是 JSON 布尔值:写成 "true" / 1 时前端会解析成关闭,
 * 属于"配了却不生效"的静默错误,所以在保存阶段直接拒绝。</p>
 */
class ListConfigServiceImplTest {

    @Test
    void createConfigRejectsNonBooleanSelectable() {
        ListConfigServiceImpl service = new ListConfigServiceImpl(
            mock(ListConfigMapper.class), mock(SystemMenuMapper.class), new ObjectMapper());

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
            mock(ListConfigMapper.class), mock(SystemMenuMapper.class), new ObjectMapper());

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
            mock(ListConfigMapper.class), mock(SystemMenuMapper.class), new ObjectMapper());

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
            mock(ListConfigMapper.class), mock(SystemMenuMapper.class), new ObjectMapper());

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
            mock(ListConfigMapper.class), mock(SystemMenuMapper.class), new ObjectMapper());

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
            mock(ListConfigMapper.class), mock(SystemMenuMapper.class), new ObjectMapper());

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service.createConfig(actionRequest(
                "[{\"action\":\"config-create\",\"label\":\"新增\",\"position\":\"toolbar\","
                    + "\"actionType\":\"create\",\"submit\":{\"api\":\"../system/config\"}}]")));
        assertTrue(exception.getMessage().contains("submit.api"),
            "报错应指出 submit.api 不是站内相对路径,实际:" + exception.getMessage());
    }

    @Test
    void createConfigRejectsUnsupportedStatusMethod() {
        ListConfigServiceImpl service = new ListConfigServiceImpl(
            mock(ListConfigMapper.class), mock(SystemMenuMapper.class), new ObjectMapper());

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
            mock(ListConfigMapper.class), mock(SystemMenuMapper.class), new ObjectMapper());

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service.createConfig(crudRequest(
                "{\"api\":{\"base\":\"/system/test\",\"status\":{\"path\":\"../status\"}}}")));
        assertTrue(exception.getMessage().contains("status.path"),
            "报错应指出 status.path 不是站内相对路径,实际:" + exception.getMessage());
    }

    @Test
    void createConfigRejectsBlankStatusField() {
        ListConfigServiceImpl service = new ListConfigServiceImpl(
            mock(ListConfigMapper.class), mock(SystemMenuMapper.class), new ObjectMapper());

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
            mock(ListConfigMapper.class), mock(SystemMenuMapper.class), new ObjectMapper());

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service.createConfig(pageRequest("{\"tree\":\"yes\"}")));
        assertTrue(exception.getMessage().contains("tree"),
            "报错应指出 tree 类型不对,实际:" + exception.getMessage());
    }

    @Test
    void createConfigRejectsTreeWithoutPagedFalse() {
        // 树表固定全量取数,配了 tree 却仍走分页会让前端解析不了嵌套 children
        ListConfigServiceImpl service = new ListConfigServiceImpl(
            mock(ListConfigMapper.class), mock(SystemMenuMapper.class), new ObjectMapper());

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service.createConfig(pageRequest("{\"tree\":true}")));
        assertTrue(exception.getMessage().contains("paged"),
            "报错应指出 tree=true 必须 paged=false,实际:" + exception.getMessage());
    }

    @Test
    void createConfigRejectsInvalidSelectionMode() {
        ListConfigServiceImpl service = new ListConfigServiceImpl(
            mock(ListConfigMapper.class), mock(SystemMenuMapper.class), new ObjectMapper());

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
            mock(ListConfigMapper.class), mock(SystemMenuMapper.class), new ObjectMapper());

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service.createConfig(actionRequest(
                "[{\"action\":\"org-create-child\",\"label\":\"新增下级\",\"position\":\"toolbar\","
                    + "\"actionType\":\"create\",\"seedFromSelection\":{\"parentId\":\"\"}}]")));
        assertTrue(exception.getMessage().contains("seedFromSelection"),
            "报错应指出 seedFromSelection 的值不能为空,实际:" + exception.getMessage());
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
