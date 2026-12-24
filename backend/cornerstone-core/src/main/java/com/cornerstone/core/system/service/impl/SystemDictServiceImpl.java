package com.cornerstone.core.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.model.ConditionQuery;
import com.cornerstone.core.common.model.PageSortSupport;
import com.cornerstone.core.common.status.CommonStatus;
import com.cornerstone.core.system.domain.SystemDictItemEntity;
import com.cornerstone.core.system.domain.SystemDictTypeEntity;
import com.cornerstone.core.system.dto.DictItemCreateRequest;
import com.cornerstone.core.system.dto.DictItemUpdateRequest;
import com.cornerstone.core.system.dto.DictItemView;
import com.cornerstone.core.system.dto.DictOptionGroupView;
import com.cornerstone.core.system.dto.DictTypeCreateRequest;
import com.cornerstone.core.system.dto.DictTypeUpdateRequest;
import com.cornerstone.core.system.dto.DictTypeView;
import com.cornerstone.core.system.dto.DictUsageView;
import com.cornerstone.core.system.mapper.SystemDictItemMapper;
import com.cornerstone.core.system.mapper.SystemDictTypeMapper;
import com.cornerstone.core.system.service.DictUsageService;
import com.cornerstone.core.system.service.SystemDictService;
import java.text.Collator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SystemDictServiceImpl implements SystemDictService {

    /** 查询下拉里的「未分类」哨兵，仅用于筛选，不会写回字典分类字段 */
    private static final String UNCATEGORIZED = "__uncategorized__";
    /** 标签颜色取值与 Element Plus 的 el-tag type 对齐；空表示不渲染标签 */
    private static final Set<String> TAG_TYPES = Set.of("primary", "success", "info", "warning", "danger");

    /** 字典类型列表可排序字段：与 columns_json 的 sortable 列一一对应，其余字段一律中文 400 */
    private static final Map<String, Function<DictTypeView, ?>> TYPE_SORTABLE = Map.of(
        "typeCode", DictTypeView::typeCode,
        "category", DictTypeView::category,
        "typeName", DictTypeView::typeName,
        "itemCount", DictTypeView::itemCount,
        "status", DictTypeView::status);

    /** 字典条目列表可排序字段：与 columns_json 的 sortable 列一一对应 */
    private static final Map<String, Function<DictItemView, ?>> ITEM_SORTABLE = Map.of(
        "itemCode", DictItemView::itemCode,
        "itemName", DictItemView::itemName,
        "itemValue", DictItemView::itemValue,
        "sortNo", DictItemView::sortNo,
        "status", DictItemView::status);

    private final SystemDictTypeMapper typeMapper;
    private final SystemDictItemMapper itemMapper;
    private final DictUsageService dictUsageService;

    public SystemDictServiceImpl(SystemDictTypeMapper typeMapper, SystemDictItemMapper itemMapper,
                                 DictUsageService dictUsageService) {
        this.typeMapper = typeMapper;
        this.itemMapper = itemMapper;
        this.dictUsageService = dictUsageService;
    }

    @Override
    public List<DictTypeView> listTypes() {
        List<SystemDictTypeEntity> types = typeMapper.selectList(new LambdaQueryWrapper<SystemDictTypeEntity>()
            .orderByAsc(SystemDictTypeEntity::getTypeCode));
        Map<Long, Long> itemCounts = loadItemCounts();
        return types.stream()
            .map(type -> toTypeView(type, itemCounts.getOrDefault(type.getId(), 0L), List.of()))
            .toList();
    }

    @Override
    public List<DictTypeView> searchTypes(String keyword, String category, String status) {
        return searchTypes(keyword, category, status, null);
    }

    @Override
    public List<DictTypeView> searchTypes(String keyword, String category, String status, ConditionQuery query) {
        String normalizedKeyword = normalize(keyword);
        String normalizedCategory = normalizeCategory(category);
        String normalizedStatus = normalizeCategory(status);

        List<SystemDictTypeEntity> types = typeMapper.selectList(new LambdaQueryWrapper<SystemDictTypeEntity>()
            .orderByAsc(SystemDictTypeEntity::getTypeCode));
        List<SystemDictTypeEntity> filteredTypes = types.stream()
            .filter(type -> matchesCategory(type, normalizedCategory))
            .filter(type -> normalizedStatus == null || normalizedStatus.equals(type.getStatus()))
            .toList();

        Map<Long, Long> itemCounts = loadItemCounts();
        if (normalizedKeyword == null || normalizedKeyword.isBlank()) {
            List<DictTypeView> views = filteredTypes.stream()
                .map(type -> toTypeView(type, itemCounts.getOrDefault(type.getId(), 0L), List.of()))
                .toList();
            return PageSortSupport.sortList(views, query == null ? new ConditionQuery() : query, TYPE_SORTABLE);
        }

        // 关键字口径与旧版一致：类型编码/名称/备注，或所属条目的编码/名称/值。
        // 分类/状态先把类型范围收窄，条目命中只能把已在这个范围里的类型带回来。
        String keywordLower = normalizedKeyword.toLowerCase(Locale.ROOT);
        if (keywordLower.length() > 64) {
            keywordLower = keywordLower.substring(0, 64);
        }
        final String searchKeyword = keywordLower;
        Set<Long> filteredTypeIds = filteredTypes.stream()
            .map(SystemDictTypeEntity::getId)
            .collect(Collectors.toSet());
        Set<Long> matchedTypeIds = new HashSet<>();
        for (SystemDictTypeEntity type : filteredTypes) {
            if (containsIgnoreCase(type.getTypeCode(), searchKeyword)
                || containsIgnoreCase(type.getTypeName(), searchKeyword)
                || containsIgnoreCase(type.getRemark(), searchKeyword)) {
                matchedTypeIds.add(type.getId());
            }
        }

        // 条目命中同样带回所属类型，管理页可以按「我记得选项、不记得类型」直接定位
        List<SystemDictItemEntity> matchedItems = itemMapper.selectList(new LambdaQueryWrapper<SystemDictItemEntity>()
            .and(wrapper -> wrapper
                .like(SystemDictItemEntity::getItemCode, searchKeyword)
                .or().like(SystemDictItemEntity::getItemName, searchKeyword)
                .or().like(SystemDictItemEntity::getItemValue, searchKeyword))
            .orderByAsc(SystemDictItemEntity::getSortNo)
            .orderByAsc(SystemDictItemEntity::getItemCode)
            .last("LIMIT 300"));
        Map<Long, List<DictItemView>> matchedItemsByType = new HashMap<>();
        for (SystemDictItemEntity item : matchedItems) {
            if (!filteredTypeIds.contains(item.getTypeId())) {
                continue;
            }
            matchedTypeIds.add(item.getTypeId());
            matchedItemsByType.computeIfAbsent(item.getTypeId(), key -> new ArrayList<>()).add(toItemView(item));
        }

        List<DictTypeView> views = filteredTypes.stream()
            .filter(type -> matchedTypeIds.contains(type.getId()))
            .map(type -> toTypeView(
                type,
                itemCounts.getOrDefault(type.getId(), 0L),
                matchedItemsByType.getOrDefault(type.getId(), List.of())))
            .toList();
        return PageSortSupport.sortList(views, query == null ? new ConditionQuery() : query, TYPE_SORTABLE);
    }

    @Override
    public List<DictItemView> listItems(String typeCode) {
        SystemDictTypeEntity type = requireTypeByCode(typeCode);
        return itemMapper.selectList(new LambdaQueryWrapper<SystemDictItemEntity>()
                .eq(SystemDictItemEntity::getTypeId, type.getId())
                .orderByAsc(SystemDictItemEntity::getSortNo)
                .orderByAsc(SystemDictItemEntity::getItemCode))
            .stream()
            .map(this::toItemView)
            .toList();
    }

    @Override
    public List<DictItemView> listItemsByTypeId(Long typeId, String keyword, String status) {
        return listItemsByTypeId(typeId, keyword, status, null);
    }

    @Override
    public List<DictItemView> listItemsByTypeId(Long typeId, String keyword, String status, ConditionQuery query) {
        // 页面尚未选中类型时不查库：返回空数组由列表展示空态
        if (typeId == null) {
            return List.of();
        }
        requireType(typeId);
        String normalizedKeyword = normalize(keyword);
        String normalizedStatus = normalizeCategory(status);
        LambdaQueryWrapper<SystemDictItemEntity> wrapper = new LambdaQueryWrapper<SystemDictItemEntity>()
            .eq(SystemDictItemEntity::getTypeId, typeId);
        if (normalizedStatus != null) {
            wrapper.eq(SystemDictItemEntity::getStatus, normalizedStatus);
        }
        if (normalizedKeyword != null && !normalizedKeyword.isBlank()) {
            String keywordLower = normalizedKeyword.toLowerCase(Locale.ROOT);
            if (keywordLower.length() > 64) {
                keywordLower = keywordLower.substring(0, 64);
            }
            final String searchKeyword = keywordLower;
            wrapper.and(inner -> inner
                .like(SystemDictItemEntity::getItemCode, searchKeyword)
                .or().like(SystemDictItemEntity::getItemName, searchKeyword)
                .or().like(SystemDictItemEntity::getItemValue, searchKeyword));
        }
        wrapper.orderByAsc(SystemDictItemEntity::getSortNo)
            .orderByAsc(SystemDictItemEntity::getItemCode);
        List<DictItemView> views = itemMapper.selectList(wrapper)
            .stream()
            .map(this::toItemView)
            .toList();
        return PageSortSupport.sortList(views, query == null ? new ConditionQuery() : query, ITEM_SORTABLE);
    }

    @Override
    public List<String> listCategories() {
        // 类型表体量很小(几十行),直接取全量在内存里去重排序,避免额外维护聚合 SQL
        List<SystemDictTypeEntity> types = typeMapper.selectList(new LambdaQueryWrapper<SystemDictTypeEntity>()
            .orderByAsc(SystemDictTypeEntity::getTypeCode));
        List<String> categories = types.stream()
            .map(SystemDictTypeEntity::getCategory)
            .map(this::normalizeCategory)
            .filter(java.util.Objects::nonNull)
            .distinct()
            .collect(Collectors.toCollection(ArrayList::new));
        categories.sort(Collator.getInstance(Locale.CHINA));
        return categories;
    }

    @Override
    public List<DictOptionGroupView> listOptions(List<String> typeCodes) {
        List<SystemDictTypeEntity> types = typeMapper.selectList(new LambdaQueryWrapper<SystemDictTypeEntity>()
                .eq(SystemDictTypeEntity::getStatus, CommonStatus.ACTIVE)
                .orderByAsc(SystemDictTypeEntity::getTypeCode));
        if (typeCodes != null && !typeCodes.isEmpty()) {
            types = types.stream()
                .filter(type -> typeCodes.contains(type.getTypeCode()))
                .toList();
        }
        if (types.isEmpty()) {
            return List.of();
        }
        List<Long> typeIds = types.stream().map(SystemDictTypeEntity::getId).toList();
        Map<Long, List<DictItemView>> itemsByTypeId = itemMapper.selectList(new LambdaQueryWrapper<SystemDictItemEntity>()
                .in(SystemDictItemEntity::getTypeId, typeIds)
                .eq(SystemDictItemEntity::getStatus, CommonStatus.ACTIVE)
                .orderByAsc(SystemDictItemEntity::getSortNo)
                .orderByAsc(SystemDictItemEntity::getItemCode))
            .stream()
            .map(this::toItemView)
            .collect(Collectors.groupingBy(DictItemView::typeId));
        return types.stream()
            .map(type -> new DictOptionGroupView(
                type.getTypeCode(),
                type.getTypeName(),
                itemsByTypeId.getOrDefault(type.getId(), List.of())))
            .toList();
    }

    @Override
    @Transactional
    public DictTypeView createType(DictTypeCreateRequest request) {
        SystemDictTypeEntity entity = new SystemDictTypeEntity();
        entity.setTypeCode(normalize(request.typeCode()));
        entity.setTypeName(normalize(request.typeName()));
        entity.setCategory(normalizeCategory(request.category()));
        entity.setStatus(CommonStatus.requireValidOrDefault("字典类型状态", request.status()));
        entity.setRemark(request.remark());
        entity.setDeleted(Boolean.FALSE);
        try {
            typeMapper.insert(entity);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "字典类型已存在：" + entity.getTypeCode());
        }
        return toTypeView(entity, 0L, List.of());
    }

    @Override
    @Transactional
    public DictTypeView updateType(Long id, DictTypeUpdateRequest request) {
        SystemDictTypeEntity entity = requireType(id);
        entity.setTypeName(normalize(request.typeName()));
        entity.setCategory(normalizeCategory(request.category()));
        entity.setStatus(CommonStatus.requireValidIfPresent("字典类型状态", request.status()));
        entity.setRemark(request.remark());
        typeMapper.updateById(entity);
        return toTypeView(entity, countItems(id), List.of());
    }

    @Override
    @Transactional
    public void deleteType(Long id) {
        SystemDictTypeEntity entity = requireType(id);
        // 被页面配置引用时先拦：只删条目不够，留着类型被引用会让配置里的下拉变空
        List<DictUsageView> usages = dictUsageService.listUsages(entity.getTypeCode());
        if (!usages.isEmpty()) {
            String preview = usages.stream()
                .limit(3)
                .map(usage -> usage.sourceTypeName() + "「" + firstText(usage.sourceName(), usage.sourceCode()) + "」")
                .collect(Collectors.joining("、"));
            String suffix = usages.size() > 3 ? " 等 " + usages.size() + " 处" : "";
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "字典类型仍被" + preview + suffix + "引用，请先在对应配置中解除引用后再删除："
                    + entity.getTypeCode());
        }
        Long itemCount = itemMapper.selectCount(new LambdaQueryWrapper<SystemDictItemEntity>()
            .eq(SystemDictItemEntity::getTypeId, id));
        if (itemCount != null && itemCount > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "字典类型下仍存在条目，请先删除条目：" + entity.getTypeCode());
        }
        typeMapper.physicalDeleteById(id);
    }

    @Override
    @Transactional
    public DictItemView createItem(DictItemCreateRequest request) {
        requireType(request.typeId());
        SystemDictItemEntity entity = new SystemDictItemEntity();
        entity.setTypeId(request.typeId());
        entity.setItemCode(normalize(request.itemCode()));
        entity.setItemName(normalize(request.itemName()));
        entity.setItemValue(normalize(request.itemValue()));
        entity.setSortNo(request.sortNo() == null ? 0 : request.sortNo());
        entity.setStatus(CommonStatus.requireValidOrDefault("字典条目状态", request.status()));
        entity.setTagType(normalizeTagType(request.tagType()));
        entity.setRemark(request.remark());
        entity.setDeleted(Boolean.FALSE);
        try {
            itemMapper.insert(entity);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "字典条目已存在：" + entity.getItemCode());
        }
        return toItemView(entity);
    }

    @Override
    @Transactional
    public DictItemView updateItem(Long id, DictItemUpdateRequest request) {
        SystemDictItemEntity entity = requireItem(id);
        entity.setItemName(normalize(request.itemName()));
        entity.setItemValue(normalize(request.itemValue()));
        entity.setSortNo(request.sortNo() == null ? 0 : request.sortNo());
        entity.setStatus(CommonStatus.requireValidIfPresent("字典条目状态", request.status()));
        entity.setTagType(normalizeTagType(request.tagType()));
        entity.setRemark(request.remark());
        itemMapper.updateById(entity);
        return toItemView(entity);
    }

    @Override
    @Transactional
    public void deleteItem(Long id) {
        requireItem(id);
        itemMapper.physicalDeleteById(id);
    }

    private DictTypeView toTypeView(SystemDictTypeEntity entity, long itemCount, List<DictItemView> matchedItems) {
        return new DictTypeView(
            entity.getId(),
            entity.getTypeCode(),
            entity.getTypeName(),
            entity.getCategory(),
            entity.getStatus(),
            entity.getRemark(),
            itemCount,
            matchedItems
        );
    }

    private Map<Long, Long> loadItemCounts() {
        Map<Long, Long> counts = new HashMap<>();
        for (Map<String, Object> row : itemMapper.countItemsByType()) {
            counts.put(toLong(row.get("type_id")), toLong(row.get("item_count")));
        }
        return counts;
    }

    private long countItems(Long typeId) {
        Long count = itemMapper.selectCount(new LambdaQueryWrapper<SystemDictItemEntity>()
            .eq(SystemDictItemEntity::getTypeId, typeId));
        return count == null ? 0L : count;
    }

    private long toLong(Object value) {
        return value instanceof Number number ? number.longValue() : 0L;
    }

    private boolean containsIgnoreCase(String value, String keywordLower) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(keywordLower);
    }

    /** 分类过滤：哨兵值 __uncategorized__ 匹配空分类，其余按去空白后的文本精确匹配 */
    private boolean matchesCategory(SystemDictTypeEntity type, String normalizedCategory) {
        if (normalizedCategory == null) {
            return true;
        }
        String category = normalizeCategory(type.getCategory());
        if (UNCATEGORIZED.equals(normalizedCategory)) {
            return category == null;
        }
        return normalizedCategory.equals(category);
    }

    private DictItemView toItemView(SystemDictItemEntity entity) {
        return new DictItemView(
            entity.getId(),
            entity.getTypeId(),
            entity.getItemCode(),
            entity.getItemName(),
            entity.getItemValue(),
            entity.getSortNo(),
            entity.getStatus(),
            entity.getRemark(),
            entity.getTagType()
        );
    }

    private SystemDictTypeEntity requireType(Long id) {
        SystemDictTypeEntity entity = typeMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "字典类型不存在：" + id);
        }
        return entity;
    }

    private SystemDictTypeEntity requireTypeByCode(String typeCode) {
        SystemDictTypeEntity entity = typeMapper.selectOne(new LambdaQueryWrapper<SystemDictTypeEntity>()
            .eq(SystemDictTypeEntity::getTypeCode, normalize(typeCode)));
        if (entity == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "字典类型不存在：" + typeCode);
        }
        return entity;
    }

    private SystemDictItemEntity requireItem(Long id) {
        SystemDictItemEntity entity = itemMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "字典条目不存在：" + id);
        }
        return entity;
    }

    private String normalizeCategory(String value) {
        String normalized = normalize(value);
        return normalized == null || normalized.isBlank() ? null : normalized;
    }

    private String normalize(String value) {
        return value == null ? null : value.trim();
    }

    /** 标签颜色只接受 Element Plus 的五个语义色；空串归一为空（不渲染标签） */
    private String normalizeTagType(String value) {
        String normalized = normalize(value);
        if (normalized == null || normalized.isBlank()) {
            return null;
        }
        if (!TAG_TYPES.contains(normalized)) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "标签颜色不支持：" + normalized + "，可选值 " + TAG_TYPES);
        }
        return normalized;
    }

    private String firstText(String first, String second) {
        if (first != null && !first.isBlank()) {
            return first;
        }
        return second == null ? "" : second;
    }
}
