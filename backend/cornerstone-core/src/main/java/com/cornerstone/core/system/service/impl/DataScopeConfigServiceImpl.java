package com.cornerstone.core.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.auth.context.AuthContext;
import com.cornerstone.core.auth.scope.DataScopeApplier;
import com.cornerstone.core.auth.scope.DataScopeBinding;
import com.cornerstone.core.auth.scope.DataScopeColumnMode;
import com.cornerstone.core.auth.scope.DataScopeResource;
import com.cornerstone.core.auth.scope.DataScopeResourceRegistry;
import com.cornerstone.core.auth.scope.RoleDataScopeDimension;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.system.domain.entity.DataScopeResourceBindingEntity;
import com.cornerstone.core.system.domain.entity.DataScopeResourceEntity;
import com.cornerstone.core.system.domain.entity.DynamicTableEntity;
import com.cornerstone.core.system.dto.DataScopeConfigBindingView;
import com.cornerstone.core.system.dto.DataScopeConfigDimensionView;
import com.cornerstone.core.system.dto.DataScopeConfigSaveRequest;
import com.cornerstone.core.system.dto.DataScopeConfigView;
import com.cornerstone.core.system.dto.DataScopeResourceSummaryView;
import com.cornerstone.core.system.dto.DynamicColumnView;
import com.cornerstone.core.system.mapper.DataScopeResourceBindingMapper;
import com.cornerstone.core.system.mapper.DataScopeResourceMapper;
import com.cornerstone.core.system.mapper.DynamicTableMapper;
import com.cornerstone.core.system.service.DataScopeConfigService;
import com.cornerstone.core.system.service.DynamicSchemaService;
import com.cornerstone.core.system.service.support.DynamicQuerySupport;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 数据范围资源配置维护。
 *
 * <p>资源分两类：代码声明的业务表（{@code DataScopeResourceContributor}）与已登记的动态表
 * （物理表名）。页面配置按资源键整体覆盖代码声明；清除页面配置后代码资源自动恢复默认绑定，
 * 动态表恢复不做行级过滤。维度必须有执行器且收窄方式在维度开放范围内，列必须是物理表真实存在的
 * 数字列。保存与清除都在事务提交后刷新 {@link DataScopeResourceRegistry}，下一次请求即按新配置过滤。</p>
 */
@Service
public class DataScopeConfigServiceImpl implements DataScopeConfigService {

    private final DynamicTableMapper dynamicTableMapper;
    private final DynamicSchemaService dynamicSchemaService;
    private final DataScopeResourceMapper dataScopeResourceMapper;
    private final DataScopeResourceBindingMapper dataScopeResourceBindingMapper;
    private final DataScopeResourceRegistry dataScopeResourceRegistry;
    private final DataScopeApplier dataScopeApplier;
    private final List<RoleDataScopeDimension> dimensions;

    public DataScopeConfigServiceImpl(DynamicTableMapper dynamicTableMapper,
                                      DynamicSchemaService dynamicSchemaService,
                                      DataScopeResourceMapper dataScopeResourceMapper,
                                      DataScopeResourceBindingMapper dataScopeResourceBindingMapper,
                                      DataScopeResourceRegistry dataScopeResourceRegistry,
                                      DataScopeApplier dataScopeApplier,
                                      List<RoleDataScopeDimension> dimensions) {
        this.dynamicTableMapper = dynamicTableMapper;
        this.dynamicSchemaService = dynamicSchemaService;
        this.dataScopeResourceMapper = dataScopeResourceMapper;
        this.dataScopeResourceBindingMapper = dataScopeResourceBindingMapper;
        this.dataScopeResourceRegistry = dataScopeResourceRegistry;
        this.dataScopeApplier = dataScopeApplier;
        this.dimensions = dimensions;
    }

    @Override
    public List<DataScopeResourceSummaryView> listResources() {
        Map<String, ResourceSummaryBuilder> byKey = new LinkedHashMap<>();
        for (DataScopeResource code : dataScopeResourceRegistry.allCode()) {
            byKey.put(code.key(), new ResourceSummaryBuilder(
                code.key(), code.label(), true, false, code.bindings()));
        }
        List<DynamicTableEntity> dynamicTables = dynamicTableMapper.selectList(null);
        if (dynamicTables != null) {
            for (DynamicTableEntity table : dynamicTables) {
                if (table == null || table.getPhysicalTable() == null) {
                    continue;
                }
                ResourceSummaryBuilder builder = byKey.computeIfAbsent(table.getPhysicalTable(),
                    key -> new ResourceSummaryBuilder(
                        key, table.getTableName(), false, true, List.of()));
                builder.dynamicTable = true;
                if (!builder.codeDeclared) {
                    builder.label = table.getTableName();
                }
            }
        }
        List<DataScopeResourceEntity> configured = dataScopeResourceMapper.selectList(null);
        if (configured != null && !configured.isEmpty()) {
            Map<Long, List<DataScopeResourceBindingEntity>> bindingsByResource = new LinkedHashMap<>();
            List<DataScopeResourceBindingEntity> allBindings = dataScopeResourceBindingMapper.selectList(null);
            if (allBindings != null) {
                for (DataScopeResourceBindingEntity binding : allBindings) {
                    bindingsByResource.computeIfAbsent(binding.getResourceId(), key -> new ArrayList<>())
                        .add(binding);
                }
            }
            for (DataScopeResourceEntity resource : configured) {
                if (resource == null || resource.getResourceKey() == null) {
                    continue;
                }
                ResourceSummaryBuilder builder = byKey.computeIfAbsent(resource.getResourceKey(),
                    key -> new ResourceSummaryBuilder(
                        key, resource.getLabel(), false, false, List.of()));
                builder.configured = true;
                if (!builder.codeDeclared && !builder.dynamicTable) {
                    builder.label = resource.getLabel();
                }
                builder.configuredBindings = bindingsByResource
                    .getOrDefault(resource.getId(), List.of()).stream()
                    .map(this::toBindingView)
                    .toList();
            }
        }
        return byKey.values().stream()
            .sorted(Comparator.comparing((ResourceSummaryBuilder item) -> !item.codeDeclared)
                .thenComparing(item -> !item.dynamicTable)
                .thenComparing(item -> item.resourceKey))
            .map(builder -> new DataScopeResourceSummaryView(
                builder.resourceKey,
                builder.label,
                builder.codeDeclared,
                builder.dynamicTable,
                builder.configured,
                builder.configured
                    ? builder.configuredBindings
                    : builder.defaultBindings.stream().map(this::toBindingView).toList()))
            .toList();
    }

    @Override
    public DataScopeConfigView getByKey(String resourceKey) {
        String key = requireResourceKey(resourceKey);
        DataScopeResource codeResource = dataScopeResourceRegistry.findCode(key).orElse(null);
        DynamicTableEntity dynamicTable = findDynamicTableByPhysical(key);
        if (codeResource == null && dynamicTable == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "数据范围资源不存在：" + key);
        }
        List<DynamicColumnView> tableColumns = tableColumns(key, codeResource, dynamicTable);
        List<DynamicColumnView> numericColumns = tableColumns.stream()
            .filter(column -> "number".equals(column.dataType()))
            .toList();
        DataScopeResourceEntity resource = findResource(key);
        List<DataScopeConfigBindingView> bindings = resource == null
            ? List.of() : loadBindings(resource.getId());
        List<DataScopeConfigBindingView> defaultBindings = codeResource == null
            ? List.of()
            : codeResource.bindings().stream().map(this::toBindingView).toList();
        String label = codeResource != null ? codeResource.label()
            : (resource != null ? resource.getLabel() : dynamicTable.getTableName());
        return new DataScopeConfigView(
            dynamicTable == null ? null : dynamicTable.getId(),
            dynamicTable == null ? "" : dynamicTable.getTableCode(),
            key,
            label,
            key,
            label,
            resource != null,
            codeResource != null,
            availableDimensions(),
            numericColumns,
            defaultBindings,
            bindings);
    }

    @Override
    @Transactional
    public DataScopeConfigView saveByKey(String resourceKey, DataScopeConfigSaveRequest request) {
        String key = requireResourceKey(resourceKey);
        DataScopeResource codeResource = dataScopeResourceRegistry.findCode(key).orElse(null);
        DynamicTableEntity dynamicTable = findDynamicTableByPhysical(key);
        if (codeResource == null && dynamicTable == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "数据范围资源不存在：" + key);
        }
        List<DataScopeConfigSaveRequest.Binding> requested =
            request == null || request.bindings() == null ? List.of() : request.bindings();
        if (requested.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "请至少配置一个数据范围维度");
        }
        List<DynamicColumnView> tableColumns = tableColumns(key, codeResource, dynamicTable);
        Set<String> seenDimensions = new LinkedHashSet<>();
        List<DataScopeBinding> bindings = new ArrayList<>();
        for (DataScopeConfigSaveRequest.Binding binding : requested) {
            if (binding == null) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "维度绑定不能为空");
            }
            String dimensionKey = DynamicQuerySupport.trimToNull(binding.dimensionKey());
            if (dimensionKey == null) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "数据范围维度不能为空");
            }
            if (!seenDimensions.add(dimensionKey)) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "同一维度只能配置一次：" + dimensionKey);
            }
            List<DataScopeColumnMode> supportedModes =
                dataScopeApplier.supportedModes(dimensionKey);
            if (supportedModes.isEmpty()) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "数据范围维度不支持页面配置：" + dimensionKey);
            }
            DataScopeColumnMode mode = parseMode(binding.mode());
            if (!supportedModes.contains(mode)) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "维度「" + dimensionKey + "」不支持该收窄方式：" + mode.name());
            }
            String columnName = DynamicQuerySupport.trimToNull(binding.column());
            if (columnName == null) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "请选择数据范围列");
            }
            DynamicColumnView column = tableColumns.stream()
                .filter(item -> item.columnName().equalsIgnoreCase(columnName))
                .findFirst()
                .orElseThrow(() -> new BusinessException(ResultCode.BAD_REQUEST,
                    "物理表不存在该列：" + columnName));
            if (!"number".equals(column.dataType())) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "数据范围列必须是数字列：" + column.columnName());
            }
            long sentinelValue = 0L;
            if (mode == DataScopeColumnMode.WITH_ALL_SENTINEL) {
                if (binding.sentinelValue() == null) {
                    throw new BusinessException(ResultCode.BAD_REQUEST,
                        "哨兵列模式必须填写哨兵值");
                }
                sentinelValue = binding.sentinelValue();
            } else if (binding.sentinelValue() != null && binding.sentinelValue() != 0L) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "只有哨兵列模式才能填写哨兵值");
            }
            bindings.add(new DataScopeBinding(
                dimensionKey, column.columnName(), mode, sentinelValue));
        }
        // 再走一次资源构造校验（列名格式、维度唯一），保证写入数据库的内容一定能被注册表加载
        String label = codeResource != null ? codeResource.label() : dynamicTable.getTableName();
        DataScopeResource resource = new DataScopeResource(key, label, bindings);
        String tableCode = dynamicTable == null ? "" : dynamicTable.getTableCode();

        Long userId = AuthContext.requireUser().userId();
        LocalDateTime now = LocalDateTime.now();
        Long resourceId = persistResource(key, tableCode, resource, userId, now);
        for (DataScopeBinding binding : resource.bindings()) {
            DataScopeResourceBindingEntity entity = new DataScopeResourceBindingEntity();
            entity.setResourceId(resourceId);
            entity.setDimensionKey(binding.dimensionKey());
            entity.setColumnName(binding.column());
            entity.setMode(binding.mode().name());
            entity.setSentinelValue(binding.sentinelValue());
            entity.setCreatedBy(userId);
            entity.setUpdatedBy(userId);
            dataScopeResourceBindingMapper.insert(entity);
        }
        refreshAfterCommit();
        return getByKey(key);
    }

    @Override
    @Transactional
    public void clearByKey(String resourceKey) {
        String key = requireResourceKey(resourceKey);
        if (dataScopeResourceRegistry.findCode(key).isEmpty()
            && findDynamicTableByPhysical(key) == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "数据范围资源不存在：" + key);
        }
        DataScopeResourceEntity existing = findResource(key);
        if (existing == null) {
            return;
        }
        dataScopeResourceBindingMapper.physicalDeleteByResourceId(existing.getId());
        dataScopeResourceMapper.physicalDeleteById(existing.getId());
        refreshAfterCommit();
    }

    @Override
    public DataScopeConfigView get(Long tableId) {
        return getByKey(requireTable(tableId).getPhysicalTable());
    }

    @Override
    @Transactional
    public DataScopeConfigView save(Long tableId, DataScopeConfigSaveRequest request) {
        return saveByKey(requireTable(tableId).getPhysicalTable(), request);
    }

    @Override
    @Transactional
    public void clear(Long tableId) {
        clearByKey(requireTable(tableId).getPhysicalTable());
    }

    @Override
    @Transactional
    public void syncLabel(Long tableId, String label) {
        DynamicTableEntity table = requireTable(tableId);
        DataScopeResourceEntity existing = findResource(table.getPhysicalTable());
        if (existing == null || Objects.equals(existing.getLabel(), label)) {
            return;
        }
        existing.setLabel(label);
        existing.setUpdatedBy(AuthContext.requireUser().userId());
        existing.setUpdatedAt(LocalDateTime.now());
        dataScopeResourceMapper.updateById(existing);
        refreshAfterCommit();
    }

    // ------------------------------------------------------------------ 内部

    private List<DynamicColumnView> tableColumns(String key, DataScopeResource codeResource,
                                                 DynamicTableEntity dynamicTable) {
        if (codeResource != null) {
            return dynamicSchemaService.columns(key);
        }
        return dynamicSchemaService.schema(key).columns();
    }

    private Long persistResource(String resourceKey, String tableCode, DataScopeResource resource,
                                 Long userId, LocalDateTime now) {
        DataScopeResourceEntity existing = findResource(resourceKey);
        if (existing == null) {
            DataScopeResourceEntity entity = new DataScopeResourceEntity();
            entity.setResourceKey(resourceKey);
            entity.setLabel(resource.label());
            entity.setTableCode(tableCode);
            entity.setPhysicalTable(resourceKey);
            entity.setCreatedBy(userId);
            entity.setUpdatedBy(userId);
            dataScopeResourceMapper.insert(entity);
            return entity.getId();
        }
        Long resourceId = existing.getId();
        dataScopeResourceBindingMapper.physicalDeleteByResourceId(resourceId);
        existing.setLabel(resource.label());
        existing.setTableCode(tableCode);
        existing.setPhysicalTable(resourceKey);
        existing.setUpdatedBy(userId);
        existing.setUpdatedAt(now);
        dataScopeResourceMapper.updateById(existing);
        return resourceId;
    }

    private List<DataScopeConfigBindingView> loadBindings(Long resourceId) {
        return dataScopeResourceBindingMapper.selectList(
                new LambdaQueryWrapper<DataScopeResourceBindingEntity>()
                    .eq(DataScopeResourceBindingEntity::getResourceId, resourceId)
                    .orderByAsc(DataScopeResourceBindingEntity::getId))
            .stream()
            .map(this::toBindingView)
            .toList();
    }

    private DataScopeColumnMode parseMode(String raw) {
        String modeName = DynamicQuerySupport.trimToNull(raw);
        if (modeName == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "收窄方式不能为空");
        }
        try {
            return DataScopeColumnMode.valueOf(modeName);
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "收窄方式不合法：" + modeName);
        }
    }

    private List<DataScopeConfigDimensionView> availableDimensions() {
        Map<String, RoleDataScopeDimension> metadata = new LinkedHashMap<>();
        List<RoleDataScopeDimension> sorted = new ArrayList<>();
        if (dimensions != null) {
            for (RoleDataScopeDimension dimension : dimensions) {
                if (dimension != null) {
                    sorted.add(dimension);
                }
            }
        }
        sorted.sort(Comparator.comparingInt(RoleDataScopeDimension::order));
        for (RoleDataScopeDimension dimension : sorted) {
            metadata.putIfAbsent(dimension.dimensionKey(), dimension);
        }
        List<DataScopeConfigDimensionView> result = new ArrayList<>();
        for (RoleDataScopeDimension dimension : metadata.values()) {
            List<DataScopeColumnMode> modes =
                dataScopeApplier.supportedModes(dimension.dimensionKey());
            if (!modes.isEmpty()) {
                result.add(new DataScopeConfigDimensionView(
                    dimension.dimensionKey(), dimension.dimensionLabel(), modeNames(modes)));
            }
        }
        // 有执行器但缺少授权维度元数据时用键兜底展示，避免已注册维度在页面上消失
        for (String dimensionKey : dataScopeApplier.dimensionKeys()) {
            if (!metadata.containsKey(dimensionKey)) {
                List<DataScopeColumnMode> modes = dataScopeApplier.supportedModes(dimensionKey);
                if (!modes.isEmpty()) {
                    result.add(new DataScopeConfigDimensionView(
                        dimensionKey, dimensionKey, modeNames(modes)));
                }
            }
        }
        return result;
    }

    private List<String> modeNames(List<DataScopeColumnMode> modes) {
        return modes.stream().map(Enum::name).toList();
    }

    private DataScopeConfigBindingView toBindingView(DataScopeBinding binding) {
        return new DataScopeConfigBindingView(
            binding.dimensionKey(),
            binding.column(),
            binding.mode().name(),
            binding.mode() == DataScopeColumnMode.WITH_ALL_SENTINEL
                ? binding.sentinelValue() : null);
    }

    private DataScopeConfigBindingView toBindingView(DataScopeResourceBindingEntity entity) {
        DataScopeColumnMode mode;
        try {
            mode = DataScopeColumnMode.valueOf(entity.getMode());
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("数据范围资源配置的收窄方式不合法：" + entity.getMode());
        }
        return new DataScopeConfigBindingView(
            entity.getDimensionKey(),
            entity.getColumnName(),
            mode.name(),
            mode == DataScopeColumnMode.WITH_ALL_SENTINEL ? entity.getSentinelValue() : null);
    }

    private DataScopeResourceEntity findResource(String resourceKey) {
        return dataScopeResourceMapper.selectOne(
            new LambdaQueryWrapper<DataScopeResourceEntity>()
                .eq(DataScopeResourceEntity::getResourceKey, resourceKey));
    }

    private DynamicTableEntity findDynamicTableByPhysical(String physicalTable) {
        return dynamicTableMapper.selectOne(
            new LambdaQueryWrapper<DynamicTableEntity>()
                .eq(DynamicTableEntity::getPhysicalTable, physicalTable));
    }

    private DynamicTableEntity requireTable(Long tableId) {
        if (tableId == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "动态表ID不能为空");
        }
        DynamicTableEntity table = dynamicTableMapper.selectById(tableId);
        if (table == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "动态表登记不存在");
        }
        return table;
    }

    private String requireResourceKey(String resourceKey) {
        String key = DynamicQuerySupport.trimToNull(resourceKey);
        if (key == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "数据范围资源键不能为空");
        }
        return key;
    }

    private void refreshAfterCommit() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    dataScopeResourceRegistry.refresh();
                }
            });
        } else {
            dataScopeResourceRegistry.refresh();
        }
    }

    private static final class ResourceSummaryBuilder {
        private final String resourceKey;
        private String label;
        private final boolean codeDeclared;
        private boolean dynamicTable;
        private boolean configured;
        private final List<DataScopeBinding> defaultBindings;
        private List<DataScopeConfigBindingView> configuredBindings = List.of();

        private ResourceSummaryBuilder(String resourceKey, String label, boolean codeDeclared,
                                       boolean dynamicTable, List<DataScopeBinding> defaultBindings) {
            this.resourceKey = resourceKey;
            this.label = label;
            this.codeDeclared = codeDeclared;
            this.dynamicTable = dynamicTable;
            this.defaultBindings = defaultBindings == null ? List.of() : defaultBindings;
        }
    }
}
