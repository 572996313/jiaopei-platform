package com.cornerstone.core.system.service;

import com.cornerstone.core.common.model.ConditionQuery;
import com.cornerstone.core.system.dto.DictItemCreateRequest;
import com.cornerstone.core.system.dto.DictItemUpdateRequest;
import com.cornerstone.core.system.dto.DictItemView;
import com.cornerstone.core.system.dto.DictOptionGroupView;
import com.cornerstone.core.system.dto.DictTypeCreateRequest;
import com.cornerstone.core.system.dto.DictTypeUpdateRequest;
import com.cornerstone.core.system.dto.DictTypeView;
import java.util.List;

public interface SystemDictService {

    List<DictTypeView> listTypes();

    /**
     * 管理页搜索：同时匹配类型编码/名称/备注与条目编码/名称/值；
     * 关键字为空时仅按分类/状态过滤。category 传 {@code __uncategorized__} 表示未分类。
     */
    List<DictTypeView> searchTypes(String keyword, String category, String status);

    /** 同 {@link #searchTypes(String, String, String)}，另支持服务端排序（sortField/sortOrder 或 sorts） */
    List<DictTypeView> searchTypes(String keyword, String category, String status, ConditionQuery query);

    List<DictItemView> listItems(String typeCode);

    /**
     * 按类型 ID 查询条目，供列表配置化页面使用；类型 ID 为空时返回空列表。
     * keyword 匹配条目编码/名称/值，status 为空表示不过滤状态。
     */
    List<DictItemView> listItemsByTypeId(Long typeId, String keyword, String status);

    /** 同 {@link #listItemsByTypeId(Long, String, String)}，另支持服务端排序（sortField/sortOrder 或 sorts） */
    List<DictItemView> listItemsByTypeId(Long typeId, String keyword, String status, ConditionQuery query);

    /** 字典类型已使用的分类清单（去空白、去重、按中文排序） */
    List<String> listCategories();

    List<DictOptionGroupView> listOptions(List<String> typeCodes);

    DictTypeView createType(DictTypeCreateRequest request);

    DictTypeView updateType(Long id, DictTypeUpdateRequest request);

    void deleteType(Long id);

    DictItemView createItem(DictItemCreateRequest request);

    DictItemView updateItem(Long id, DictItemUpdateRequest request);

    void deleteItem(Long id);
}
