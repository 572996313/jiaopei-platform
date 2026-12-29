-- ============================================================================
-- V237：低代码「页面配置」统一维护页（底座侧镜像见 cornerstone-core 的 V204，两份内容须一字不差）
--
-- 背景：列表配置与表单配置分两页维护，要看完一个页面（菜单）的列表与表单全貌
--       得在两个菜单间来回跳。新页以「页面」为中心：左侧菜单结构树（节点同时挂
--       「列表/表单」两个徽标），右侧页面详情（列表配置摘要卡 + 表单清单卡），
--       一处看完、维护完。两个旧页（列表配置 7 / 表单配置 159）第一阶段原样保留。
--
-- 本脚本做两件事：
--   1) 新增页面菜单 233「页面配置」挂「低代码配置」目录(216)，排在表单配置(20/30/35)
--      之后，sort 取 25——即列表配置(10)之后、表单配置(30)之前，呼应「列表在前、
--      表单在后」的维护顺序；
--   2) 给持有旧页（列表配置 7 或 表单配置 159）的角色补授新页入口。
--
-- 功能与接口绑定不写在本脚本：sys_feature 一旦被迁移先种行，全新库回放后
-- FeatureBootstrap 的整库播种会因「表非空」被整体跳过，所有页面的功能全丢。
-- 新页本身没有专属写接口（复用两个旧页的接口与功能键），不需要新增动作目录，
-- 页面入口按第 2 步补授；角色授权弹窗按菜单节点勾选即可生效。
--
-- 归属：sys_menu 是底座表，本文件须与核心侧 cornerstone/migration/V204 一字不差。
-- 生产兼容自查：纯 DML，无 DDL、无 CTE/窗口函数/IF()/PREPARE；
--              INSERT IGNORE + 显式 id（233 / 2330000+role_id），WHERE 按 menu_code+menu_type 定位，
--              SELECT DISTINCT 去重防同角色双来源重复，整脚本重放结果一致。
-- ============================================================================

-- 1) 新页面菜单（icon 用 Element Plus 图标名，Files 呼应「一个页面 = 列表 + 表单打包」）
INSERT IGNORE INTO `sys_menu`
    (`id`, `portal`, `parent_id`, `menu_code`, `menu_name`, `menu_type`, `path`, `component`,
     `permission_code`, `icon`, `sort_no`, `visible`, `status`, `remark`, `deleted`)
VALUES
    (233, 'admin', 216, 'system_lowcode_pages', '页面配置', 'menu', '/system/lowcode-pages',
     'system/lowcode-pages', NULL, 'Files', 25, 1, 'active',
     '以页面为中心的统一维护入口：一处查看并维护页面的列表配置与表单配置', 0);

-- 2) 持有旧页（列表配置 7 或 表单配置 159）的角色补授新页入口
--    DISTINCT 防同角色同时持有两旧页时 SELECT 出两行撞唯一键（IGNORE 也兜底）
INSERT IGNORE INTO `sys_role_menu` (`id`, `role_id`, `menu_id`, `deleted`)
SELECT DISTINCT 2330000 + rm.role_id, rm.role_id, 233, 0
FROM sys_role_menu rm
WHERE rm.deleted = 0
  AND rm.menu_id IN (7, 159);
