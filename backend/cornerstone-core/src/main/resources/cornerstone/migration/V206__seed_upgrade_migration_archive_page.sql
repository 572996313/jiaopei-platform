-- ============================================================================
-- V206：升级治理一期——迁移档案表 + 「迁移档案」页（菜单/列表配置）
--
-- 背景：产品功能要迁移到各项目库，而项目上客户改过种子配置甚至表结构；纪律靠
--       shell 脚本 + 人为遵守难持续，登记进系统用系统监督（docs/升级治理蓝图）。
--       本迁移建档案表（启动扫描器 MigrationArchiveScanner 自动登记两轨迁移的
--       分类与违规标注，读模型），并种菜单与通用列表配置——页面零宿主代码，
--       由 configurable-list 模板按 sys_list_config 渲染。
--
-- 口径：
--   1) 表不带 institution_id：档案是产品工程数据（同 sys_menu 这类系统元数据表），
--      非机构业务数据；通用列表查询不配 fixedFilters 即不做机构收窄；
--   2) 唯一键 (track, version, deleted) 形状上含 deleted（基线守护要求），但档案生命周期
--      由扫描器独占管理、deleted 恒 0、幽灵行物理删除——键语义仍等价 (track, version)，
--      软删在本表不存在（软删会让幽灵行清理变成撞唯一索引的软删堆积）；
--   3) 菜单 visible=1 但只授平台管理员（UpgradeArchiveFeatureRegistrar 引导，
--      不在迁移里种功能行——全新库 Flyway 先于 FeatureBootstrap 执行，见 V186 口径）；
--      通用列表资源的接口绑定由 GenericListBindingBootstrap 按 menu_code 幂等补绑；
--   4) 幂等：建表 DDL 一条路径；菜单 INSERT...SELECT + NOT EXISTS 按 menu_code 判重；
--      列表配置 INSERT IGNORE + 显式 id（990101，990001/990002 字典段既定种子段的邻段）。
--
-- 生产兼容自查：DDL 仅 CREATE TABLE（显式 COLLATE，无 ALTER）；DML 无 CTE/窗口函数/
--   JSON_TABLE/IF()/PREPARE；菜单 INSERT...SELECT 同表判重（V193 样板同款）。
--   半实施失败处理：表已建则重放撞 1050，先手工补菜单/列表配置，删失败行并补插
--   checksum 一致的 success=1 历史行再重启。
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
