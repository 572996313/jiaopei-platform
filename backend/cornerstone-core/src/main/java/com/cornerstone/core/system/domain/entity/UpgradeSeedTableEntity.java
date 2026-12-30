package com.cornerstone.core.system.domain.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cornerstone.core.common.model.BaseEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 升级治理三期：种子表清单（种子表纪律的维护对象）。
 *
 * <p>承载项目定制的表清单：产品迁移对清单内的表只许「缺了才插」，不许 UPDATE/REPLACE。
 * 扫描器运行期优先读本表（空表才回退 {@code MigrationLintRules.SEED_TABLES} 内置常量）；
 * CI 脚本 {@code scripts/migration-lint.sh} 仍读 {@code scripts/lib/seed-tables.sh}（双轨过渡），
 * 新增种子表两处要同步。删除入口走物理删除（删了再建同名属正常流程，唯一键含 deleted 只为过基线守护）。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_upgrade_seed_table")
@Schema(description = "升级治理-种子表清单")
public class UpgradeSeedTableEntity extends BaseEntity {

    @Schema(description = "种子表名(如 sys_menu)", requiredMode = Schema.RequiredMode.REQUIRED)
    private String tableName;

    @Schema(description = "说明(该表上的行承载哪些项目定制)")
    private String description;
}
