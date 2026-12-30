package com.cornerstone.core.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.cornerstone.core.auth.context.AuthContext;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.status.CommonStatus;
import com.cornerstone.core.system.domain.entity.DynamicTableEntity;
import com.cornerstone.core.system.dto.DynamicColumnView;
import com.cornerstone.core.system.dto.DynamicTableAvailableView;
import com.cornerstone.core.system.dto.DynamicTableCreateRequest;
import com.cornerstone.core.system.dto.DynamicTableStatusRequest;
import com.cornerstone.core.system.dto.DynamicTableUpdateRequest;
import com.cornerstone.core.system.dto.DynamicTableView;
import com.cornerstone.core.system.mapper.DynamicTableMapper;
import com.cornerstone.core.system.service.DataScopeConfigService;
import com.cornerstone.core.system.service.DynamicSchemaService;
import com.cornerstone.core.system.service.DynamicTableService;
import com.cornerstone.core.system.service.support.DynamicValueSupport;
import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 动态单表登记维护。
 *
 * <p>登记动作本身就是白名单写入：只有登记过的物理表，通用数据接口才认。
 * 表编码与物理表名创建后不可修改——前者被接口路径引用，后者换了等于换一张表。</p>
 */
@Service
public class DynamicTableServiceImpl implements DynamicTableService {

    private final DynamicTableMapper dynamicTableMapper;
    private final DynamicSchemaService dynamicSchemaService;
    private final DataScopeConfigService dataScopeConfigService;

    public DynamicTableServiceImpl(DynamicTableMapper dynamicTableMapper,
                                   DynamicSchemaService dynamicSchemaService,
                                   DataScopeConfigService dataScopeConfigService) {
        this.dynamicTableMapper = dynamicTableMapper;
        this.dynamicSchemaService = dynamicSchemaService;
        this.dataScopeConfigService = dataScopeConfigService;
    }

    @Override
    public List<DynamicTableView> list() {
        return dynamicTableMapper.selectList(
                new LambdaQueryWrapper<DynamicTableEntity>()
                    .orderByDesc(DynamicTableEntity::getCreatedAt)
                    .orderByDesc(DynamicTableEntity::getId))
            .stream()
            .map(this::toView)
            .toList();
    }

    @Override
    public List<DynamicTableAvailableView> availableTables() {
        Set<String> registered = new LinkedHashSet<>();
        for (DynamicTableEntity entity : dynamicTableMapper.selectList(null)) {
            registered.add(entity.getPhysicalTable());
        }
        return dynamicSchemaService.listTables(registered);
    }

    @Override
    public List<DynamicColumnView> columns(Long id) {
        DynamicTableEntity entity = require(id);
        return viewReadonly(entity)
            ? dynamicSchemaService.viewColumns(entity.getPhysicalTable())
            : dynamicSchemaService.schema(entity.getPhysicalTable()).columns();
    }

    @Override
    @Transactional
    public DynamicTableView create(DynamicTableCreateRequest request) {
        String tableCode = request.tableCode().trim();
        String physicalTable = request.physicalTable().trim();
        String tableKind = parseTableKind(request.tableKind());

        if (dynamicTableMapper.selectCount(new LambdaQueryWrapper<DynamicTableEntity>()
            .eq(DynamicTableEntity::getTableCode, tableCode)) > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "表编码已存在：" + tableCode);
        }
        if (dynamicTableMapper.selectCount(new LambdaQueryWrapper<DynamicTableEntity>()
            .eq(DynamicTableEntity::getPhysicalTable, physicalTable)) > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "物理表已登记：" + physicalTable);
        }

        // 登记前先跑一遍结构校验：物理表要 13 个系统列齐全、事件时间列可空；
        // 只读视图只要求存在、列名合法、带出 id 稳定键列
        if (DynamicTableEntity.KIND_VIEW_READONLY.equals(tableKind)) {
            dynamicSchemaService.viewColumns(physicalTable);
        } else {
            dynamicSchemaService.schema(physicalTable);
        }

        DynamicTableEntity entity = new DynamicTableEntity();
        entity.setTableCode(tableCode);
        entity.setPhysicalTable(physicalTable);
        entity.setTableKind(tableKind);
        entity.setTableName(request.tableName().trim());
        entity.setStatus(CommonStatus.ACTIVE);
        entity.setRemark(request.remark());
        Long userId = AuthContext.requireUser().userId();
        entity.setCreatedBy(userId);
        entity.setUpdatedBy(userId);
        dynamicTableMapper.insert(entity);
        return toView(entity);
    }

    /** 登记请求的对象类型：缺省物理表；给了值但不在词表里直接 400 */
    private static String parseTableKind(String tableKind) {
        if (tableKind == null || tableKind.isBlank()) {
            return DynamicTableEntity.KIND_TABLE;
        }
        String kind = tableKind.trim().toUpperCase(java.util.Locale.ROOT);
        if (!DynamicTableEntity.KIND_TABLE.equals(kind)
            && !DynamicTableEntity.KIND_VIEW_READONLY.equals(kind)) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "不支持的对象类型：" + tableKind + "，可选值 TABLE（物理表）、VIEW_READONLY（只读视图）");
        }
        return kind;
    }

    private static boolean viewReadonly(DynamicTableEntity entity) {
        return DynamicTableEntity.KIND_VIEW_READONLY.equals(entity.getTableKind());
    }

    @Override
    @Transactional
    public DynamicTableView update(Long id, DynamicTableUpdateRequest request) {
        DynamicTableEntity entity = require(id);
        dynamicTableMapper.update(null, new LambdaUpdateWrapper<DynamicTableEntity>()
            .eq(DynamicTableEntity::getId, id)
            .set(DynamicTableEntity::getTableName, request.tableName().trim())
            .set(DynamicTableEntity::getRemark, request.remark())
            .set(DynamicTableEntity::getUpdatedBy, AuthContext.requireUser().userId())
            .set(DynamicTableEntity::getUpdatedAt, LocalDateTime.now()));
        dataScopeConfigService.syncLabel(id, request.tableName().trim());
        entity = require(id);
        return toView(entity);
    }

    @Override
    @Transactional
    public DynamicTableView updateStatus(Long id, DynamicTableStatusRequest request) {
        require(id);
        // parseStatus 自己做去空白与非法值拒绝，留空同样报 400
        String status = DynamicValueSupport.parseStatus(request.status());
        dynamicTableMapper.update(null, new LambdaUpdateWrapper<DynamicTableEntity>()
            .eq(DynamicTableEntity::getId, id)
            .set(DynamicTableEntity::getStatus, status)
            .set(DynamicTableEntity::getUpdatedBy, AuthContext.requireUser().userId())
            .set(DynamicTableEntity::getUpdatedAt, LocalDateTime.now()));
        return toView(require(id));
    }

    @Override
    @Transactional
    public void delete(Long id) {
        DynamicTableEntity entity = require(id);
        // 先清掉该表的数据范围配置，避免登记删掉后配置残留、同名表重新登记时意外继承旧规则
        dataScopeConfigService.clear(id);
        // 登记表是配置元数据，物理删除：逻辑删墓碑会占住 (table_code, deleted) 唯一键，
        // 同一编码删一次后就再也登记不回来。
        if (dynamicTableMapper.physicalDeleteById(id) == 0) {
            throw new BusinessException(ResultCode.NOT_FOUND, "动态表登记不存在");
        }
        dynamicSchemaService.evict(entity.getPhysicalTable());
    }

    private DynamicTableEntity require(Long id) {
        DynamicTableEntity entity = dynamicTableMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "动态表登记不存在");
        }
        return entity;
    }

    private DynamicTableView toView(DynamicTableEntity entity) {
        Integer columnCount = null;
        String schemaError = null;
        try {
            columnCount = (viewReadonly(entity)
                ? dynamicSchemaService.viewColumns(entity.getPhysicalTable())
                : dynamicSchemaService.schema(entity.getPhysicalTable()).columns()).size();
        } catch (BusinessException ex) {
            // 登记后表/视图被改坏/删掉时，列表仍要能打开并显示原因，不能让整页 500
            schemaError = ex.getMessage();
        }
        return new DynamicTableView(
            entity.getId(),
            entity.getTableCode(),
            entity.getPhysicalTable(),
            entity.getTableName(),
            entity.getTableKind() == null ? DynamicTableEntity.KIND_TABLE : entity.getTableKind(),
            entity.getStatus(),
            entity.getRemark(),
            columnCount,
            schemaError,
            entity.getCreatedAt(),
            entity.getUpdatedAt());
    }
}
