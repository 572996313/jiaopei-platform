-- ============================================================================
-- V208：升级治理三期——检查规则 + 种子表清单入库 + 巡检记录
--
-- 背景：三期把「规则数据化 / 监督常态化」落到库里：
--       1) sys_upgrade_rule      检查规则（4 条内置规则键，扫描器读启用规则决定
--                                是否计违规/是否标破坏性；规则键与代码实现绑定）；
--       2) sys_upgrade_seed_table 种子表清单（替代 scripts/lib/seed-tables.sh 的
--                                数据职责，扫描器优先读本表、空表回退内置常量；
--                                CI 脚本仍读 scripts/lib/seed-tables.sh，双轨过渡）；
--       3) sys_upgrade_inspection 巡检记录（定时/手动巡检的结果快照）。
--       页面为静态路由（前端 UpgradeDashboardView / UpgradeRuleManagementView），
--       菜单 component 存路由键；功能键与接口绑定由 UpgradeSupervisionFeatureRegistrar
--       启动引导补齐（不在迁移里种功能行，见 V186 口径）。
--
-- 口径：
--   1) 三张表均无 institution_id：升级治理是产品工程数据（同 V206/V207），非机构业务数据；
--   2) sys_upgrade_rule / sys_upgrade_seed_table 本身是种子表（项目可就地改启停/清单），
--      已同步登记进 scripts/lib/seed-tables.sh 与 MigrationLintRules.SEED_TABLES；
--      本脚本对它们的写入一律 INSERT IGNORE（缺了才插，不覆盖项目改动）；
--   3) 唯一键 (rule_key, deleted) / (table_name, deleted) 形状含 deleted（基线守护）；
--      种子表清单的删除入口走物理删除（删了再建同名属正常流程，见 AGENTS 逻辑删除唯一键收口）；
--   4) 幂等：DDL 仅 CREATE TABLE 一条路径；种子 INSERT IGNORE；菜单 INSERT...SELECT + NOT EXISTS。
--
-- 生产兼容自查：纯 DDL（CREATE TABLE 显式 COLLATE，列全带 COMMENT，无 ALTER）+ DML 幂等守卫；
--   无 CTE/窗口函数/JSON_TABLE/IF()/PREPARE；菜单 INSERT...SELECT 同表判重（V193 样板同款）。
--   半实施失败处理：表已建则重放撞 1050，先手工补种子/菜单，删失败行并补插 checksum 一致的
--   success=1 历史行再重启。
-- ============================================================================

CREATE TABLE `sys_upgrade_rule` (
  `id`          bigint       NOT NULL COMMENT '主键ID',
  `rule_key`    varchar(64)  NOT NULL COMMENT '规则键(与代码里的检查实现一一对应,如 seed.insert.guard-required)',
  `rule_name`   varchar(64)  NOT NULL COMMENT '规则名称',
  `description` varchar(500) DEFAULT NULL COMMENT '规则说明(中文,展示在规则维护页)',
  `severity`    varchar(16)  NOT NULL DEFAULT 'BLOCK' COMMENT '严重度(BLOCK=阻断计违规,WARN=提醒不计违规)',
  `enabled`     tinyint(1)   NOT NULL DEFAULT 1 COMMENT '是否启用(1=启用,0=停用，停用后扫描器跳过该规则)',
  `sort_no`     int          NOT NULL DEFAULT 0 COMMENT '排序',
  `remark`      varchar(500) DEFAULT NULL COMMENT '备注',
  `created_at`  datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `created_by`  bigint       DEFAULT NULL COMMENT '创建人ID',
  `updated_at`  datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `updated_by`  bigint       DEFAULT NULL COMMENT '更新人ID',
  `deleted`     tinyint(1)   NOT NULL DEFAULT 0 COMMENT '逻辑删除标识(0=未删除,1=已删除)',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_upgrade_rule_key` (`rule_key`, `deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='升级治理-检查规则(规则数据化,扫描器读启用规则)';

CREATE TABLE `sys_upgrade_seed_table` (
  `id`          bigint       NOT NULL COMMENT '主键ID',
  `table_name`  varchar(64)  NOT NULL COMMENT '种子表名(如 sys_menu)',
  `description` varchar(500) DEFAULT NULL COMMENT '说明(该表上的行承载哪些项目定制)',
  `created_at`  datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `created_by`  bigint       DEFAULT NULL COMMENT '创建人ID',
  `updated_at`  datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `updated_by`  bigint       DEFAULT NULL COMMENT '更新人ID',
  `deleted`     tinyint(1)   NOT NULL DEFAULT 0 COMMENT '逻辑删除标识(0=未删除,1=已删除，删除入口走物理删除)',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_upgrade_seed_table_name` (`table_name`, `deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='升级治理-种子表清单(种子表纪律的维护对象)';

CREATE TABLE `sys_upgrade_inspection` (
  `id`            bigint       NOT NULL COMMENT '主键ID',
  `run_at`        datetime     NOT NULL COMMENT '巡检时间',
  `trigger_type`  varchar(16)  NOT NULL DEFAULT 'MANUAL' COMMENT '触发方式(MANUAL=手动,SCHEDULED=定时)',
  `finding_count` int          NOT NULL DEFAULT 0 COMMENT '发现条数',
  `warn_count`    int          NOT NULL DEFAULT 0 COMMENT '其中待关注(WARN)条数',
  `summary`       varchar(500) DEFAULT NULL COMMENT '巡检摘要',
  `findings_json` text         COMMENT '巡检发现快照(JSON数组)',
  `created_at`    datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `created_by`    bigint       DEFAULT NULL COMMENT '创建人ID',
  `updated_at`    datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `updated_by`    bigint       DEFAULT NULL COMMENT '更新人ID',
  `deleted`       tinyint(1)   NOT NULL DEFAULT 0 COMMENT '逻辑删除标识(0=未删除,1=已删除)',
  PRIMARY KEY (`id`),
  KEY `idx_upgrade_inspection_run_at` (`run_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='升级治理-巡检记录(定时/手动巡检的结果快照)';

-- 内置检查规则：4 条规则键与 MigrationLintRules 的检查实现一一对应。
-- 规则键由代码实现，页面只维护启停/名称/说明/严重度/备注，不新增规则键。
INSERT IGNORE INTO `sys_upgrade_rule`
    (`id`, `rule_key`, `rule_name`, `description`, `severity`, `enabled`, `sort_no`, `remark`, `deleted`)
VALUES
(990130, 'seed.insert.guard-required', '种子表 INSERT 必须带守卫',
 '种子表上的 INSERT 必须是 INSERT IGNORE 或带 NOT EXISTS 判重（缺了才插），否则升级重放会插回项目删过/改过的行',
 'BLOCK', 1, 10, '迁移档案违规数 = 本条 + 种子表 UPDATE/REPLACE + 建表缺 COLLATE', 0),
(990131, 'seed.update.forbidden', '种子表禁止 UPDATE/REPLACE',
 '种子表上的 UPDATE / REPLACE INTO / ON DUPLICATE KEY 一律禁止：升级会覆盖项目定制，纠正产品配置走升级工单的人工核对清单',
 'BLOCK', 1, 20, '历史存量迁移里的种子 UPDATE 属现状，新迁移须过 scripts/migration-lint.sh', 0),
(990132, 'ddl.collate-required', '建表必须显式写 COLLATE',
 'CREATE TABLE 未显式写 COLLATE 会随服务器默认排序规则漂移（如漂成 0900），必须写 COLLATE= 或 COLLATE 空格',
 'BLOCK', 1, 30, NULL, 0),
(990133, 'ddl.destructive-warning', '破坏性 DDL 提醒',
 'DROP TABLE/COLUMN、MODIFY/CHANGE COLUMN 属破坏性 DDL：单独成文件、头部注释标注、升级前逐项目评估，必要时摘出分批执行',
 'WARN', 1, 40, '不计入违规数，只标破坏性；迁移档案「破坏性」列与升级清单的 BREAK 分类由它控制', 0);

-- 种子表清单初值（与 scripts/lib/seed-tables.sh 同步；含升级治理自身两张配置表）
INSERT IGNORE INTO `sys_upgrade_seed_table`
    (`id`, `table_name`, `description`, `deleted`)
VALUES
(990160, 'sys_menu', '菜单（页面/目录节点）', 0),
(990161, 'sys_feature', '页面功能', 0),
(990162, 'sys_feature_api', '功能接口绑定', 0),
(990163, 'sys_role', '角色', 0),
(990164, 'sys_role_feature', '角色功能授权', 0),
(990165, 'sys_role_menu', '角色菜单授权', 0),
(990166, 'sys_dict_type', '字典类型', 0),
(990167, 'sys_dict_item', '字典条目', 0),
(990168, 'sys_list_config', '通用列表配置', 0),
(990169, 'sys_form_config', '通用表单配置', 0),
(990170, 'sys_workbench', '工作台', 0),
(990171, 'sys_workbench_card', '工作台卡片', 0),
(990172, 'sys_workbench_role_rel', '工作台角色关联', 0),
(990173, 'sys_workbench_user_pref', '工作台用户偏好', 0),
(990174, 'sys_system_config', '系统参数', 0),
(990175, 'sys_data_source', '数据源', 0),
(990176, 'sys_dynamic_table', '动态表登记', 0),
(990177, 'sys_code_rule', '编码规则', 0),
(990178, 'sys_data_scope_resource', '数据范围资源', 0),
(990179, 'sys_data_scope_resource_binding', '数据范围资源绑定', 0),
(990180, 'sys_job_template', '岗位模板', 0),
(990181, 'sys_job_template_item', '岗位模板明细', 0),
(990182, 'sys_job_template_scope', '岗位模板数据范围档位', 0),
(990183, 'sys_upgrade_rule', '升级治理检查规则（升级治理自身配置）', 0),
(990184, 'sys_upgrade_seed_table', '升级治理种子表清单（升级治理自身配置）', 0);

-- 「监督看板」页：挂「系统运维」目录下（按 menu_code 定位父节点，不硬编码 id）
INSERT INTO `sys_menu`
    (`id`, `portal`, `parent_id`, `menu_code`, `menu_name`, `menu_type`,
     `path`, `component`, `props_json`, `permission_code`, `icon`, `sort_no`,
     `visible`, `status`, `remark`, `deleted`)
SELECT 990120, 'admin', p.`id`, 'system_upgrade_dashboard', '监督看板', 'menu',
       '/system/upgrade-dashboard', 'system/upgrade-dashboard',
       NULL, NULL, 'DataAnalysis', 28,
       1, 'active', '升级治理：迁移合规、项目滞后、未闭环工单与巡检发现', 0
FROM `sys_menu` p
WHERE p.`menu_code` = 'system_ops' AND p.`menu_type` = 'catalog' AND p.`deleted` = 0
  AND NOT EXISTS (
      SELECT 1 FROM `sys_menu` m WHERE m.`menu_code` = 'system_upgrade_dashboard'
  );

-- 「规则维护」页：挂「系统运维」目录下
INSERT INTO `sys_menu`
    (`id`, `portal`, `parent_id`, `menu_code`, `menu_name`, `menu_type`,
     `path`, `component`, `props_json`, `permission_code`, `icon`, `sort_no`,
     `visible`, `status`, `remark`, `deleted`)
SELECT 990121, 'admin', p.`id`, 'system_upgrade_rules', '规则维护', 'menu',
       '/system/upgrade-rules', 'system/upgrade-rules',
       NULL, NULL, 'Setting', 29,
       1, 'active', '升级治理：检查规则启停与种子表清单维护', 0
FROM `sys_menu` p
WHERE p.`menu_code` = 'system_ops' AND p.`menu_type` = 'catalog' AND p.`deleted` = 0
  AND NOT EXISTS (
      SELECT 1 FROM `sys_menu` m WHERE m.`menu_code` = 'system_upgrade_rules'
  );
