package com.cornerstone.core.system.service.impl;

import com.cornerstone.core.system.domain.SystemDictItemEntity;
import com.cornerstone.core.system.domain.SystemDictTypeEntity;
import com.cornerstone.core.system.dto.DictTypeUpdateRequest;
import com.cornerstone.core.system.dto.DictTypeView;
import com.cornerstone.core.system.mapper.SystemDictItemMapper;
import com.cornerstone.core.system.mapper.SystemDictTypeMapper;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SystemDictServiceImplTest {

    @Mock
    private SystemDictTypeMapper typeMapper;

    @Mock
    private SystemDictItemMapper itemMapper;

    private SystemDictServiceImpl service() {
        return new SystemDictServiceImpl(typeMapper, itemMapper);
    }

    private SystemDictTypeEntity type(Long id, String code, String name, String category) {
        SystemDictTypeEntity entity = new SystemDictTypeEntity();
        entity.setId(id);
        entity.setTypeCode(code);
        entity.setTypeName(name);
        entity.setCategory(category);
        entity.setStatus("active");
        return entity;
    }

    private SystemDictItemEntity item(Long id, Long typeId, String code, String name, String value) {
        SystemDictItemEntity entity = new SystemDictItemEntity();
        entity.setId(id);
        entity.setTypeId(typeId);
        entity.setItemCode(code);
        entity.setItemName(name);
        entity.setItemValue(value);
        entity.setSortNo(10);
        entity.setStatus("active");
        return entity;
    }

    @Test
    void listTypesBringsCategoryAndItemCount() {
        SystemDictTypeEntity commonStatus = type(1L, "common_status", "通用状态", "系统通用");
        when(typeMapper.selectList(any())).thenReturn(List.of(commonStatus));
        when(itemMapper.countItemsByType())
            .thenReturn(List.of(Map.of("type_id", 1L, "item_count", 2L)));

        List<DictTypeView> views = service().listTypes();

        assertEquals(1, views.size());
        assertEquals("系统通用", views.get(0).category());
        assertEquals(2L, views.get(0).itemCount());
        assertTrue(views.get(0).matchedItems().isEmpty());
    }

    @Test
    void searchTypesMatchesItemsAndReturnsTheirType() {
        SystemDictTypeEntity commonStatus = type(1L, "common_status", "通用状态", "系统通用");
        SystemDictTypeEntity paymentMethod = type(2L, "fee_payment_method", "收款方式", "收费与财务");
        SystemDictTypeEntity roomType = type(3L, "room_type", "教室类型", "组织与场地");
        when(typeMapper.selectList(any())).thenReturn(List.of(commonStatus, paymentMethod, roomType));
        when(itemMapper.countItemsByType()).thenReturn(List.of(
            Map.of("type_id", 1L, "item_count", 2L),
            Map.of("type_id", 2L, "item_count", 5L),
            Map.of("type_id", 3L, "item_count", 2L)
        ));
        when(itemMapper.selectList(any()))
            .thenReturn(List.of(item(77L, 2L, "wechat", "微信", "wechat")));

        List<DictTypeView> views = service().searchTypes("微信");

        assertEquals(1, views.size());
        assertEquals("fee_payment_method", views.get(0).typeCode());
        assertEquals(5L, views.get(0).itemCount());
        assertEquals(1, views.get(0).matchedItems().size());
        assertEquals("微信", views.get(0).matchedItems().get(0).itemName());
    }

    @Test
    void searchTypesMatchesTypeName() {
        SystemDictTypeEntity commonStatus = type(1L, "common_status", "通用状态", "系统通用");
        SystemDictTypeEntity paymentMethod = type(2L, "fee_payment_method", "收款方式", "收费与财务");
        when(typeMapper.selectList(any())).thenReturn(List.of(commonStatus, paymentMethod));
        when(itemMapper.countItemsByType()).thenReturn(List.of());
        when(itemMapper.selectList(any())).thenReturn(List.of());

        List<DictTypeView> views = service().searchTypes("收款");

        assertEquals(1, views.size());
        assertEquals("fee_payment_method", views.get(0).typeCode());
        assertTrue(views.get(0).matchedItems().isEmpty());
    }

    @Test
    void updateTypePersistsAndCanClearCategory() {
        SystemDictTypeEntity entity = type(2L, "fee_payment_method", "收款方式", "收费与财务");
        when(typeMapper.selectById(2L)).thenReturn(entity);
        when(itemMapper.selectCount(any())).thenReturn(5L);
        when(typeMapper.updateById(any(SystemDictTypeEntity.class))).thenReturn(1);

        service().updateType(2L, new DictTypeUpdateRequest("收款方式", null, "active", null));

        ArgumentCaptor<SystemDictTypeEntity> captor = ArgumentCaptor.forClass(SystemDictTypeEntity.class);
        verify(typeMapper).updateById(captor.capture());
        assertNull(captor.getValue().getCategory());
    }
}
