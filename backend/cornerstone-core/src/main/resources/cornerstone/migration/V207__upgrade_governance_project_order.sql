-- ============================================================================
-- V207：升级治理二期——项目台账 + 偏差登记 + 升级工单（状态机）
--
-- 背景：升级治理一期已落「迁移档案」读模型（V206）。二期把「升级前人工核对」
--       流程化：项目登记在册（含当前版本与偏差台账），升级是工单——按版本区间
--       从档案生成核对清单，逐条签核，状态机顺位推进，验收通过才回写项目版本。
--       页面为静态路由（前端 UpgradeProjectManagementView / UpgradeOrderManagementView），
--       菜单 component 存路由键；功能键与接口绑定由 UpgradeGovernanceFeatureRegistrar
--       启动引导补齐（不在迁移里种功能行，见 V186 口径）。
--
-- 口径：
--   1) 四张表均无 institution_id：升级治理是产品工程数据（同 V206 档案表），非机构业务数据；
--   2) 唯一键 (project_code, deleted) 形状含 deleted（基线守护）；其余表普通索引不含 deleted；
--   3) 工单状态机（保留的工作流状态，非 CommonStatus）：CHECKLIST_PENDING → CHECKLIST_DONE
--      → REPLAY_VERIFIED → EXECUTED → ACCEPTED，任意非终态可 CANCELLED；
--   4) 幂等：DDL 仅 CREATE TABLE 一条路径；菜单 INSERT...SELECT + NOT EXISTS 按 menu_code 判重。
--
-- 生产兼容自查：纯 DDL（CREATE TABLE 显式 COLLATE，列全带 COMMENT，无 ALTER）+ DML 幂等守卫；
--   无 CTE/窗口函数/JSON_TABLE/IF()/PREPARE；菜单 INSERT...SELECT 同表判重（V193 样板同款）。
--   半实施失败处理：表已建则重放撞 1050，先手工补菜单，删失败行并补插 checksum 一致的
--   success=1 历史行再重启。
-- ============================================================================

CREATE TABLE `sys_upgrade_project` (
  `id`               bigint       NOT NULL COMMENT '主键ID',
  `project_code`     varchar(64)  NOT NULL COMMENT '项目编码(全局唯一,如 px-school-a)',
  `project_name`     varchar(128) NOT NULL COMMENT '项目名称',
  `app_version`      int          NOT NULL DEFAULT 0 COMMENT '项目当前 app 轨迁移版本(0=未登记)',
  `core_version`     int          NOT NULL DEFAULT 0 COMMENT '项目当前 core 轨迁移版本(0=未登记)',
  `last_upgrade_at`  datetime     DEFAULT NULL COMMENT '最近一次升级验收时间',
  `status`           varchar(32)  NOT NULL DEFAULT 'active' COMMENT '状态(active=启用,disabled=停用)',
  `remark`           varchar(500) DEFAULT NULL COMMENT '备注',
  `created_at`       datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `created_by`       bigint       DEFAULT NULL COMMENT '创建人ID',
  `updated_at`       datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `updated_by`       bigint       DEFAULT NULL COMMENT '更新人ID',
  `deleted`          tinyint(1)   NOT NULL DEFAULT 0 COMMENT '逻辑删除标识(0=未删除,1=已删除)',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_upgrade_project_code` (`project_code`, `deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='升级治理-项目台账';

CREATE TABLE `sys_upgrade_project_deviation` (
  `id`               bigint       NOT NULL COMMENT '主键ID',
  `project_id`       bigint       NOT NULL COMMENT '所属项目ID',
  `deviation_type`   varchar(16)  NOT NULL COMMENT '偏差类型(SCHEMA=表结构,CONFIG=配置,CODE=代码)',
  `target_name`      varchar(191) NOT NULL COMMENT '偏差对象(表名/配置项/模块名)',
  `description`      varchar(500) DEFAULT NULL COMMENT '偏差说明(改了什么、为什么)',
  `created_at`       datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `created_by`       bigint       DEFAULT NULL COMMENT '创建人ID',
  `updated_at`       datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `updated_by`       bigint       DEFAULT NULL COMMENT '更新人ID',
  `deleted`          tinyint(1)   NOT NULL DEFAULT 0 COMMENT '逻辑删除标识(0=未删除,1=已删除)',
  PRIMARY KEY (`id`),
  KEY `idx_upgrade_deviation_project` (`project_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='升级治理-项目偏差登记';

CREATE TABLE `sys_upgrade_order` (
  `id`                   bigint       NOT NULL COMMENT '主键ID',
  `project_id`           bigint       NOT NULL COMMENT '项目ID',
  `project_name`         varchar(128) NOT NULL COMMENT '项目名称(建单时快照)',
  `from_app_version`     int          NOT NULL DEFAULT 0 COMMENT '升级前 app 轨版本(建单时快照)',
  `from_core_version`    int          NOT NULL DEFAULT 0 COMMENT '升级前 core 轨版本(建单时快照)',
  `target_app_version`   int          NOT NULL DEFAULT 0 COMMENT '目标 app 轨版本',
  `target_core_version`  int          NOT NULL DEFAULT 0 COMMENT '目标 core 轨版本',
  `status`               varchar(32)  NOT NULL DEFAULT 'CHECKLIST_PENDING' COMMENT '工单状态(CHECKLIST_PENDING=待核对,CHECKLIST_DONE=核对完成,REPLAY_VERIFIED=回放已验证,EXECUTED=已执行,ACCEPTED=已验收,CANCELLED=已取消)',
  `checklist_done_at`    datetime     DEFAULT NULL COMMENT '核对完成时间',
  `replay_verified_at`   datetime     DEFAULT NULL COMMENT '回放验证时间',
  `executed_at`          datetime     DEFAULT NULL COMMENT '执行时间',
  `accepted_at`          datetime     DEFAULT NULL COMMENT '验收时间',
  `cancelled_at`         datetime     DEFAULT NULL COMMENT '取消时间',
  `remark`               varchar(500) DEFAULT NULL COMMENT '备注',
  `created_at`           datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `created_by`           bigint       DEFAULT NULL COMMENT '创建人ID',
  `updated_at`           datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `updated_by`           bigint       DEFAULT NULL COMMENT '更新人ID',
  `deleted`              tinyint(1)   NOT NULL DEFAULT 0 COMMENT '逻辑删除标识(0=未删除,1=已删除)',
  PRIMARY KEY (`id`),
  KEY `idx_upgrade_order_project` (`project_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='升级治理-升级工单';

CREATE TABLE `sys_upgrade_order_item` (
  `id`             bigint       NOT NULL COMMENT '主键ID',
  `order_id`       bigint       NOT NULL COMMENT '所属工单ID',
  `track`          varchar(16)  NOT NULL COMMENT '迁移轨道(app=应用业务,core=底座)',
  `version`        int          NOT NULL COMMENT '迁移版本号',
  `title`          varchar(128) DEFAULT NULL COMMENT '迁移标题(建单时从档案快照)',
  `category`       varchar(16)  DEFAULT NULL COMMENT '迁移主分类(SEED/FIX/SEED_FIX/BREAK/DDL/DML)',
  `seed_tables`    varchar(500) DEFAULT NULL COMMENT '涉及的种子表(逗号分隔)',
  `violations`     int          NOT NULL DEFAULT 0 COMMENT '违规语句数(建单时快照)',
  `destructive`    tinyint(1)   NOT NULL DEFAULT 0 COMMENT '是否含破坏性DDL(建单时快照)',
  `check_result`   varchar(16)  NOT NULL DEFAULT 'PENDING' COMMENT '核对结论(PENDING=待核对,CONFIRMED=已确认,RISKY=有风险,WAIVED=摘出)',
  `check_note`     varchar(500) DEFAULT NULL COMMENT '核对备注',
  `checked_by`     bigint       DEFAULT NULL COMMENT '核对人ID',
  `checked_at`     datetime     DEFAULT NULL COMMENT '核对时间',
  `created_at`     datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `created_by`     bigint       DEFAULT NULL COMMENT '创建人ID',
  `updated_at`     datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `updated_by`     bigint       DEFAULT NULL COMMENT '更新人ID',
  `deleted`        tinyint(1)   NOT NULL DEFAULT 0 COMMENT '逻辑删除标识(0=未删除,1=已删除)',
  PRIMARY KEY (`id`),
  KEY `idx_upgrade_order_item_order` (`order_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='升级治理-升级工单核对清单明细';

-- 「项目台账」页：挂「系统运维」目录下（按 menu_code 定位父节点，不硬编码 id）
INSERT INTO `sys_menu`
    (`id`, `portal`, `parent_id`, `menu_code`, `menu_name`, `menu_type`,
     `path`, `component`, `props_json`, `permission_code`, `icon`, `sort_no`,
     `visible`, `status`, `remark`, `deleted`)
SELECT 990110, 'admin', p.`id`, 'system_upgrade_projects', '项目台账', 'menu',
       '/system/upgrade-projects', 'system/upgrade-projects',
       NULL, NULL, 'Collection', 26,
       1, 'active', '升级治理：项目登记、当前版本与偏差台账', 0
FROM `sys_menu` p
WHERE p.`menu_code` = 'system_ops' AND p.`menu_type` = 'catalog' AND p.`deleted` = 0
  AND NOT EXISTS (
      SELECT 1 FROM `sys_menu` m WHERE m.`menu_code` = 'system_upgrade_projects'
  );

-- 「升级工单」页：挂「系统运维」目录下
INSERT INTO `sys_menu`
    (`id`, `portal`, `parent_id`, `menu_code`, `menu_name`, `menu_type`,
     `path`, `component`, `props_json`, `permission_code`, `icon`, `sort_no`,
     `visible`, `status`, `remark`, `deleted`)
SELECT 990111, 'admin', p.`id`, 'system_upgrade_orders', '升级工单', 'menu',
       '/system/upgrade-orders', 'system/upgrade-orders',
       NULL, NULL, 'Document', 27,
       1, 'active', '升级治理：升级工单核对清单与状态机', 0
FROM `sys_menu` p
WHERE p.`menu_code` = 'system_ops' AND p.`menu_type` = 'catalog' AND p.`deleted` = 0
  AND NOT EXISTS (
      SELECT 1 FROM `sys_menu` m WHERE m.`menu_code` = 'system_upgrade_orders'
  );
