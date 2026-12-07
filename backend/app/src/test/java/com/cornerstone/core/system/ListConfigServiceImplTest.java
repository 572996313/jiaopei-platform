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
}
