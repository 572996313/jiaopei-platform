-- ============================================================================
-- V242：升级治理二期——项目台账 + 偏差登记 + 升级工单（教培侧镜像）
--
-- 归属：四张表与「项目台账/升级工单」两页是底座能力，本文件须与核心侧
--   cornerstone-core/src/main/resources/cornerstone/migration/V207__upgrade_governance_project_order.sql
--   的 SQL 内容一字不差（镜像维护口径，改任何一边必须同步另一边）。
--
-- 生产兼容自查：与核心侧 V207 相同（DDL 仅 CREATE TABLE 显式 COLLATE；菜单
--   INSERT...SELECT + NOT EXISTS 幂等；无 CTE/窗口函数/JSON_TABLE/IF()/PREPARE）。
--   半实施失败处理同核心侧注释。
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
