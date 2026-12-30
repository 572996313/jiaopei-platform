package com.cornerstone.core.system;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.system.domain.entity.UpgradeMigrationArchiveEntity;
import com.cornerstone.core.system.domain.entity.UpgradeOrderEntity;
import com.cornerstone.core.system.domain.entity.UpgradeOrderItemEntity;
import com.cornerstone.core.system.domain.entity.UpgradeProjectDeviationEntity;
import com.cornerstone.core.system.domain.entity.UpgradeProjectEntity;
import com.cornerstone.core.system.dto.UpgradeOrderCreateRequest;
import com.cornerstone.core.system.dto.UpgradeOrderDetailView;
import com.cornerstone.core.system.dto.UpgradeProjectSaveRequest;
import com.cornerstone.core.system.mapper.UpgradeMigrationArchiveMapper;
import com.cornerstone.core.system.mapper.UpgradeOrderItemMapper;
import com.cornerstone.core.system.mapper.UpgradeOrderMapper;
import com.cornerstone.core.system.mapper.UpgradeProjectDeviationMapper;
import com.cornerstone.core.system.mapper.UpgradeProjectMapper;
import com.cornerstone.core.system.service.impl.UpgradeGovernanceServiceImpl;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 升级治理二期：升级工单状态机与核对清单生成的单元测试。
 *
 * <p>锁定的行为边界：建单按版本区间快照档案生成清单、同一项目只允许一张在途工单、
 * 核对完成要求无待核对且无有风险、状态顺位推进带当前状态条件、验收回写项目版本且
 * 校验版本未被改动过、终态不可取消。事务与真实 SQL 语义由集成环境验证。</p>
 */
@ExtendWith(MockitoExtension.class)
class UpgradeGovernanceServiceImplTest {

    /** 单独跑本测试时没有 Spring 上下文，lambda 列名缓存要手动初始化（LambdaUpdateWrapper.set 会立即取列名） */
    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, UpgradeProjectEntity.class);
        TableInfoHelper.initTableInfo(assistant, UpgradeProjectDeviationEntity.class);
        TableInfoHelper.initTableInfo(assistant, UpgradeOrderEntity.class);
        TableInfoHelper.initTableInfo(assistant, UpgradeOrderItemEntity.class);
        TableInfoHelper.initTableInfo(assistant, UpgradeMigrationArchiveEntity.class);
    }

    @Mock
    private UpgradeProjectMapper projectMapper;
    @Mock
    private UpgradeProjectDeviationMapper deviationMapper;
    @Mock
    private UpgradeOrderMapper orderMapper;
    @Mock
    private UpgradeOrderItemMapper itemMapper;
    @Mock
    private UpgradeMigrationArchiveMapper archiveMapper;

    private UpgradeGovernanceServiceImpl service() {
        return new UpgradeGovernanceServiceImpl(projectMapper, deviationMapper, orderMapper, itemMapper,
            archiveMapper);
    }

    private UpgradeProjectEntity project(Long id, int appVersion, int coreVersion) {
        UpgradeProjectEntity entity = new UpgradeProjectEntity();
        entity.setId(id);
        entity.setProjectCode("px-school-a");
        entity.setProjectName("某某培训学校");
        entity.setAppVersion(appVersion);
        entity.setCoreVersion(coreVersion);
        entity.setStatus("active");
        return entity;
    }

    private UpgradeOrderEntity order(Long id, String status) {
        UpgradeOrderEntity entity = new UpgradeOrderEntity();
        entity.setId(id);
        entity.setProjectId(1L);
        entity.setProjectName("某某培训学校");
        entity.setFromAppVersion(240);
        entity.setFromCoreVersion(205);
        entity.setTargetAppVersion(241);
        entity.setTargetCoreVersion(206);
        entity.setStatus(status);
        return entity;
    }

    private UpgradeOrderItemEntity item(Long id, String checkResult) {
        UpgradeOrderItemEntity entity = new UpgradeOrderItemEntity();
        entity.setId(id);
        entity.setOrderId(900L);
        entity.setTrack("app");
        entity.setVersion(241);
        entity.setTitle("部门管理页切换通用单表列表查询");
        entity.setCheckResult(checkResult);
        return entity;
    }

    private UpgradeMigrationArchiveEntity archive(String track, int version) {
        UpgradeMigrationArchiveEntity entity = new UpgradeMigrationArchiveEntity();
        entity.setTrack(track);
        entity.setVersion(version);
        entity.setTitle("迁移 " + version);
        entity.setCategory("DDL");
        entity.setViolations(0);
        entity.setDestructive(false);
        return entity;
    }

    @Test
    void createOrderSnapshotsArchiveIntoChecklist() {
        when(projectMapper.selectById(1L)).thenReturn(project(1L, 240, 205));
        when(orderMapper.selectList(any())).thenReturn(List.of());
        when(archiveMapper.selectList(any())).thenReturn(List.of(
            archive("app", 241), archive("core", 206)));
        AtomicReference<UpgradeOrderEntity> insertedOrder = new AtomicReference<>();
        List<UpgradeOrderItemEntity> insertedItems = new ArrayList<>();
        when(orderMapper.insert(any(UpgradeOrderEntity.class))).thenAnswer(invocation -> {
            UpgradeOrderEntity entity = invocation.getArgument(0);
            entity.setId(900L);
            insertedOrder.set(entity);
            return 1;
        });
        when(itemMapper.insert(any(UpgradeOrderItemEntity.class))).thenAnswer(invocation -> {
            insertedItems.add(invocation.getArgument(0));
            return 1;
        });
        when(orderMapper.selectById(900L)).thenAnswer(invocation -> insertedOrder.get());
        when(itemMapper.selectList(any())).thenAnswer(invocation -> insertedItems);
        when(deviationMapper.selectList(any())).thenReturn(List.of());

        UpgradeOrderDetailView detail = service().createOrder(
            new UpgradeOrderCreateRequest(1L, 241, 206, "季度升级"));

        assertEquals("CHECKLIST_PENDING", detail.order().status());
        assertEquals(240, detail.order().fromAppVersion());
        assertEquals(205, detail.order().fromCoreVersion());
        assertEquals(2, detail.items().size());
        assertEquals(2, detail.order().itemTotal());
        assertEquals(2, detail.order().itemPending());
        assertEquals("app", detail.items().get(0).track());
        assertEquals(241, detail.items().get(0).version());
        assertEquals("PENDING", detail.items().get(0).checkResult());
        assertEquals("core", detail.items().get(1).track());
        assertEquals(206, detail.items().get(1).version());
    }

    @Test
    void createOrderRejectsSameTargetVersion() {
        when(projectMapper.selectById(1L)).thenReturn(project(1L, 240, 205));

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service().createOrder(new UpgradeOrderCreateRequest(1L, 240, 205, null)));

        assertEquals(ResultCode.BAD_REQUEST, exception.getResultCode());
        assertTrue(exception.getMessage().contains("未高于"), exception.getMessage());
        verify(orderMapper, never()).insert(any(UpgradeOrderEntity.class));
    }

    @Test
    void createOrderRejectsWhenActiveOrderExists() {
        when(projectMapper.selectById(1L)).thenReturn(project(1L, 240, 205));
        when(orderMapper.selectList(any())).thenReturn(List.of(order(900L, "EXECUTED")));

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service().createOrder(new UpgradeOrderCreateRequest(1L, 241, 206, null)));

        assertEquals(ResultCode.BAD_REQUEST, exception.getResultCode());
        assertTrue(exception.getMessage().contains("进行中"), exception.getMessage());
        verify(archiveMapper, never()).selectList(any());
    }

    @Test
    void advanceChecklistPendingRejectsPendingItems() {
        when(orderMapper.selectById(900L)).thenReturn(order(900L, "CHECKLIST_PENDING"));
        when(itemMapper.selectList(any())).thenReturn(List.of(
            item(1L, "CONFIRMED"), item(2L, "PENDING")));

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service().advanceOrder(900L));

        assertEquals(ResultCode.BAD_REQUEST, exception.getResultCode());
        assertTrue(exception.getMessage().contains("未核对"), exception.getMessage());
        verify(orderMapper, never()).update(isNull(), any());
    }

    @Test
    void advanceChecklistPendingRejectsRiskyItems() {
        when(orderMapper.selectById(900L)).thenReturn(order(900L, "CHECKLIST_PENDING"));
        when(itemMapper.selectList(any())).thenReturn(List.of(
            item(1L, "CONFIRMED"), item(2L, "RISKY")));

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service().advanceOrder(900L));

        assertEquals(ResultCode.BAD_REQUEST, exception.getResultCode());
        assertTrue(exception.getMessage().contains("有风险"), exception.getMessage());
        verify(orderMapper, never()).update(isNull(), any());
    }

    @Test
    void advanceChecklistPendingCompletesWhenAllSignedOff() {
        UpgradeOrderEntity order = order(900L, "CHECKLIST_PENDING");
        when(orderMapper.selectById(900L)).thenReturn(order);
        when(itemMapper.selectList(any())).thenReturn(List.of(
            item(1L, "CONFIRMED"), item(2L, "WAIVED")));
        when(orderMapper.update(isNull(), any())).thenReturn(1);
        when(deviationMapper.selectList(any())).thenReturn(List.of());

        UpgradeOrderDetailView detail = service().advanceOrder(900L);

        assertEquals("CHECKLIST_DONE", detail.order().status());
        verify(orderMapper).update(isNull(), any());
    }

    @Test
    void advanceRejectsWhenConditionalUpdateAffectsNoRow() {
        when(orderMapper.selectById(900L)).thenReturn(order(900L, "CHECKLIST_DONE"));
        when(orderMapper.update(isNull(), any())).thenReturn(0);

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service().advanceOrder(900L));

        assertTrue(exception.getMessage().contains("状态已变化"), exception.getMessage());
    }

    @Test
    void advanceAcceptWritesBackProjectVersions() {
        UpgradeOrderEntity order = order(900L, "EXECUTED");
        when(orderMapper.selectById(900L)).thenReturn(order);
        when(projectMapper.selectById(1L)).thenReturn(project(1L, 240, 205));
        when(orderMapper.update(isNull(), any())).thenReturn(1);
        when(itemMapper.selectList(any())).thenReturn(List.of(item(1L, "CONFIRMED")));
        when(deviationMapper.selectList(any())).thenReturn(List.of());

        UpgradeOrderDetailView detail = service().advanceOrder(900L);

        assertEquals("ACCEPTED", detail.order().status());
        verify(projectMapper).update(isNull(), any());
    }

    @Test
    void advanceAcceptRejectsWhenProjectVersionDrifted() {
        when(orderMapper.selectById(900L)).thenReturn(order(900L, "EXECUTED"));
        when(projectMapper.selectById(1L)).thenReturn(project(1L, 241, 205));

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service().advanceOrder(900L));

        assertEquals(ResultCode.BAD_REQUEST, exception.getResultCode());
        assertTrue(exception.getMessage().contains("不一致"), exception.getMessage());
        verify(projectMapper, never()).update(isNull(), any());
    }

    @Test
    void cancelRejectsTerminalOrder() {
        when(orderMapper.selectById(900L)).thenReturn(order(900L, "ACCEPTED"));

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service().cancelOrder(900L));

        assertTrue(exception.getMessage().contains("不能取消"), exception.getMessage());
        verify(orderMapper, never()).update(isNull(), any());
    }

    @Test
    void checkItemRejectsNonPendingOrder() {
        when(orderMapper.selectById(900L)).thenReturn(order(900L, "CHECKLIST_DONE"));

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service().checkItem(900L, 1L, null));

        assertEquals(ResultCode.BAD_REQUEST, exception.getResultCode());
        assertTrue(exception.getMessage().contains("待核对"), exception.getMessage());
    }

    @Test
    void createProjectRejectsDuplicateCode() {
        when(projectMapper.selectCount(any())).thenReturn(1L);

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service().createProject(
                new UpgradeProjectSaveRequest("px-school-a", "某某培训学校", 0, 0, "active", null)));

        assertEquals(ResultCode.BAD_REQUEST, exception.getResultCode());
        assertTrue(exception.getMessage().contains("项目编码已存在"), exception.getMessage());
        verify(projectMapper, never()).insert(any(UpgradeProjectEntity.class));
    }

    @Test
    void deleteProjectRejectsActiveOrders() {
        when(projectMapper.selectById(1L)).thenReturn(project(1L, 240, 205));
        when(orderMapper.selectCount(any())).thenReturn(2L);

        BusinessException exception = assertThrows(BusinessException.class,
            () -> service().deleteProject(1L));

        assertTrue(exception.getMessage().contains("进行中"), exception.getMessage());
        verify(projectMapper, never()).deleteById(any(Long.class));
    }
}
