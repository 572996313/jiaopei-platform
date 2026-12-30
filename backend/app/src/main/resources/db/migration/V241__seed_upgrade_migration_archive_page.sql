-- ============================================================================
-- V241：升级治理一期——迁移档案表 + 「迁移档案」页（教培侧镜像）
--
-- 归属：sys_upgrade_migration_archive 与「迁移档案」页是底座能力，本文件须与核心侧
--   cornerstone-core/src/main/resources/cornerstone/migration/V206__seed_upgrade_migration_archive_page.sql
--   的 SQL 内容一字不差（镜像维护口径，改任何一边必须同步另一边）。
--
-- 生产兼容自查：与核心侧 V206 相同（DDL 仅 CREATE TABLE 显式 COLLATE；DML 幂等守卫；
--   无 CTE/窗口函数/JSON_TABLE/IF()/PREPARE）。半实施失败处理同核心侧注释。
-- ============================================================================


CREATE TABLE `sys_upgrade_migration_archive` (
  `id`               bigint       NOT NULL COMMENT '主键ID',
  `track`            varchar(16)  NOT NULL COMMENT '轨道(app=应用业务,core=底座)',
  `version`          int          NOT NULL COMMENT '迁移版本号',
  `title`            varchar(128) DEFAULT NULL COMMENT '脚本名描述段',
  `file_name`        varchar(191) DEFAULT NULL COMMENT '迁移文件名',
  `category`         varchar(16)  NOT NULL DEFAULT 'DML' COMMENT '主分类(SEED=种子补缺,FIX=种子改写,SEED_FIX=两者,BREAK=破坏性DDL,DDL=普通DDL,DML=数据迁移)',
  `seed_tables`      varchar(500) DEFAULT NULL COMMENT '涉及的种子表,逗号分隔',
  `guarded`          tinyint(1)   NOT NULL DEFAULT 1 COMMENT '种子INSERT是否全部带守卫(无种子INSERT时为1)',
  `violations`       int          NOT NULL DEFAULT 0 COMMENT '违规语句数(无守卫种子INSERT+种子UPDATE/REPLACE+建表缺COLLATE)',
  `violation_detail` text         COMMENT '违规语句摘要,换行分隔,超长截断',
  `destructive`      tinyint(1)   NOT NULL DEFAULT 0 COMMENT '是否含破坏性DDL(DROP TABLE/COLUMN、MODIFY/CHANGE COLUMN)',
  `scanned_at`       datetime     DEFAULT NULL COMMENT '扫描时间',
  `created_at`       datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `created_by`       bigint       DEFAULT NULL COMMENT '创建人ID',
  `updated_at`       datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `updated_by`       bigint       DEFAULT NULL COMMENT '更新人ID',
  `deleted`          tinyint(1)   NOT NULL DEFAULT 0 COMMENT '逻辑删除标识(恒0,幽灵行走物理删除)',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_upgrade_archive_track_version` (`track`, `version`, `deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='迁移档案(升级治理读模型,启动扫描器自动登记)';

-- 「迁移档案」页：挂「系统运维」目录下，父节点按 menu_code 定位（种子 id 两轨一致，
-- 但硬编码 id 在项目侧漂移过就找错爹）。visible=1，角色默认不授（引导器只授平台管理员）。
INSERT INTO `sys_menu`
    (`id`, `portal`, `parent_id`, `menu_code`, `menu_name`, `menu_type`,
     `path`, `component`, `props_json`, `permission_code`, `icon`, `sort_no`,
     `visible`, `status`, `remark`, `deleted`)
SELECT 990100, 'admin', p.`id`, 'system_upgrade_migrations', '迁移档案', 'menu',
       '/system/upgrade-migrations', 'configurable-list',
       '{"resourceCode":"system-upgrade-migrations"}', NULL, 'Tickets', 25,
       1, 'active', '升级治理：两轨迁移分类与违规标注（读模型，启动扫描器自动登记）', 0
FROM `sys_menu` p
WHERE p.`menu_code` = 'system_ops' AND p.`menu_type` = 'catalog' AND p.`deleted` = 0
  AND NOT EXISTS (
      SELECT 1 FROM `sys_menu` m WHERE m.`menu_code` = 'system_upgrade_migrations'
  );

-- 通用列表配置：菜单 component=configurable-list 按 resourceCode 渲染，零宿主代码。
-- menu_code 必须填页面菜单编码——GenericListBindingBootstrap 靠它把页面下的功能
-- 绑到通用列表资源；keywordFields 显式声明关键字匹配列（配置驱动关键字口径）。
INSERT IGNORE INTO `sys_list_config`
    (`id`, `resource_code`, `resource_name`, `menu_code`, `endpoint`, `query_table`,
     `data_scope_resource_key`, `query_meta_json`, `page_size`,
     `columns_json`, `query_json`, `actions_json`, `form_json`, `page_json`, `dialog_json`,
     `crud_json`, `status`, `remark`, `deleted`)
VALUES
(990101, 'system-upgrade-migrations', '迁移档案', 'system_upgrade_migrations',
 '/system/lists/system-upgrade-migrations/page', 'sys_upgrade_migration_archive',
 NULL,
 '{"fixedFilters":[],"defaultSorts":[{"field":"track","order":"asc"},{"field":"version","order":"asc"}]}',
 20,
 '[
   {"prop":"track","label":"轨道","width":80,"sortable":true},
   {"prop":"version","label":"版本","width":90,"sortable":true,"align":"right"},
   {"prop":"title","label":"标题","minWidth":220,"showOverflowTooltip":true},
   {"prop":"category","label":"分类","width":110,"sortable":true},
   {"prop":"seedTables","label":"种子表","minWidth":180,"showOverflowTooltip":true},
   {"prop":"guarded","label":"守卫","width":90,"align":"center"},
   {"prop":"violations","label":"违规","width":90,"align":"right","sortable":true},
   {"prop":"destructive","label":"破坏性","width":100,"align":"center"},
   {"prop":"scannedAt","label":"扫描时间","width":170,"sortable":true,"type":"datetime"}
 ]',
 '[
   {"field":"keyword","label":"关键字","type":"input","operator":"eq","placeholder":"标题/文件名","keywordFields":["title","fileName"]},
   {"field":"track","label":"轨道","type":"select","operator":"eq","placeholder":"全部","options":[{"label":"app(业务)","value":"app"},{"label":"core(底座)","value":"core"}]},
   {"field":"category","label":"分类","type":"select","operator":"eq","placeholder":"全部","options":[{"label":"种子补缺","value":"SEED"},{"label":"种子改写","value":"FIX"},{"label":"种子双操作","value":"SEED_FIX"},{"label":"破坏性DDL","value":"BREAK"},{"label":"普通DDL","value":"DDL"},{"label":"数据迁移","value":"DML"}]},
   {"field":"violations","label":"违规数≥","type":"input","operator":"gte","placeholder":"如 1"},
   {"field":"destructive","label":"破坏性","type":"select","operator":"eq","placeholder":"全部","options":[{"label":"含破坏性DDL","value":"true"},{"label":"无","value":"false"}]}
 ]',
 '[]',
 NULL,
 '{"queryConditions":true,"description":"迁移档案由后端启动扫描器自动登记（只读），分类与违规口径见 AGENTS.md「产品 → 项目升级口径」；升级项目前按版本区间核对本页 [SEED]/[FIX]/[BREAK] 条目。"}',
 NULL,
 NULL,
 'active', '系统-迁移档案列表（升级治理一期，只读）', 0);
