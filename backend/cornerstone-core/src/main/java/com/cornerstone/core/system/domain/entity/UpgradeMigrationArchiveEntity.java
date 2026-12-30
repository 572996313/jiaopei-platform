package com.cornerstone.core.system.domain.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.common.model.BaseEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 迁移档案：升级治理一期的读模型，由启动扫描器从 classpath 迁移文件自动登记。
 *
 * <p>只存静态分类与违规标注（产品 → 项目升级口径，见 docs/升级治理蓝图），不执行任何
 * 语句；升级工单（二期）按版本区间引用本表生成核对清单。幽灵行（档案有、classpath 没有）
 * 由扫描器物理删除——本表生命周期由扫描器独占管理，唯一键 (track, version, deleted)
 * 形状上含 deleted 只为过基线守护，deleted 恒 0、语义仍等价 (track, version)；
 * 不走逻辑删除（软删会让幽灵行清理变成撞唯一索引的软删堆积）。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_upgrade_migration_archive")
@Schema(description = "迁移档案")
public class UpgradeMigrationArchiveEntity extends BaseEntity {

    @Schema(description = "轨道(app=应用业务,core=底座)", allowableValues = {"app", "core"},
        requiredMode = Schema.RequiredMode.REQUIRED)
    private String track;

    @Schema(description = "迁移版本号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer version;

    @Schema(description = "脚本名描述段,如 部门管理页切换通用单表列表查询")
    private String title;

    @Schema(description = "迁移文件名,如 V241__department_generic_list.sql")
    private String fileName;

    @Schema(description = "主分类(SEED=种子补缺,FIX=种子改写,SEED_FIX=两者,BREAK=破坏性DDL,DDL=普通DDL,DML=数据迁移)",
        allowableValues = {"SEED", "FIX", "SEED_FIX", "BREAK", "DDL", "DML"})
    private String category;

    @Schema(description = "涉及的种子表,逗号分隔")
    private String seedTables;

    @Schema(description = "种子INSERT是否全部带守卫(无种子INSERT时为true)")
    private Boolean guarded;

    @Schema(description = "违规语句数(无守卫种子INSERT+种子UPDATE/REPLACE+建表缺COLLATE)")
    private Integer violations;

    @Schema(description = "违规语句摘要,换行分隔,超长截断")
    private String violationDetail;

    @Schema(description = "是否含破坏性DDL(DROP TABLE/COLUMN、MODIFY/CHANGE COLUMN)")
    private Boolean destructive;

    @Schema(description = "扫描时间")
    private LocalDateTime scannedAt;
}
