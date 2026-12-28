-- ============================================================================
-- V232：用户管理拆页——「小程序账号」独立成页
--       （教培侧镜像，须与 cornerstone-core 的 V199 一字不差）
--
-- 背景：用户管理页原为单页双页签——「后台账号」带组织/部门左树挂 system-users 配置，
--       「小程序账号」按注册来源收窄挂 system-users-miniapp 配置（V156/V145 种下）。
--       现拆成两个独立菜单页：「用户管理」沿用左树与原配置；「小程序账号」独立成页，
--       后续低代码化各走各的。纯入口拆分：列表配置的列/查询/按钮/表单与后端接口
--       零改动，两页照旧共用 /system/users/page，小程序侧靠 registerSource 固定收窄。
--
-- 本脚本做四件事：
--   1) 新增页面菜单 232「小程序账号」挂「机构与权限」(12)，排在用户管理(20)与
--      角色管理(30)之间。path 取非嵌套的 /system/miniapp-users——导航高亮与页签
--      标题按路径段前缀匹配（/system/users/miniapp 会被 /system/users 前缀命中，
--      两个入口同时高亮、新页标题被「用户管理」抢占）；
--   2) 给持有用户管理(2)的角色补授新页入口；对应的功能授权由
--      MiniappUserFeatureRegistrar（@Order(160)）启动时按「页面 = 入口 + 默认全功能」
--      幂等补齐；
--   3) system-users-miniapp 配置的 menu_code 改挂新菜单，列表配置管理页不再把它
--      归到用户管理名下；
--   4) system-users 的 page_json.description 去掉「两个页签的分工」段，改为指向
--      新页的一句话；左树说明与注销后果两段原样保留。
--
-- 功能与接口绑定不写在本脚本：sys_feature 一旦被迁移先种行，全新库回放后
-- FeatureBootstrap 的整库播种会因「表非空」被整体跳过，所有页面的功能全丢。
-- 全新库靠动作目录（CoreActionCatalogContributor 新增 3 个 miniapp-* 动作）播种；
-- 存量库靠 MiniappUserFeatureRegistrar（@Order(160)）幂等补功能、绑接口、补授权。
--
-- 归属：sys_menu / sys_list_config 是底座表，本文件须与核心侧 cornerstone/migration/V199 一字不差。
-- 生产兼容自查：纯 DML，无 DDL、无 CTE/窗口函数/IF()/PREPARE；
--              INSERT IGNORE + 显式 id（232 / 2320000+role_id），UPDATE 按 id+编码定位，可整脚本重放。
-- ============================================================================

-- 1) 新页面菜单（icon 用 Element Plus 图标名，Iphone 呼应小程序）
INSERT IGNORE INTO `sys_menu`
    (`id`, `portal`, `parent_id`, `menu_code`, `menu_name`, `menu_type`, `path`, `component`,
     `permission_code`, `icon`, `sort_no`, `visible`, `status`, `remark`, `deleted`)
VALUES
    (232, 'admin', 12, 'system_users_miniapp', '小程序账号', 'menu', '/system/miniapp-users',
     'system/miniapp-users', NULL, 'Iphone', 25, 1, 'active',
     '微信小程序自助注册的账号：无后台口令，只能改资料、启停用或注销', 0);

-- 2) 持有用户管理(2)的角色补授新页入口
INSERT IGNORE INTO `sys_role_menu` (`id`, `role_id`, `menu_id`, `deleted`)
SELECT DISTINCT 2320000 + rm.role_id, rm.role_id, 232, 0
FROM sys_role_menu rm
WHERE rm.deleted = 0
  AND rm.menu_id = 2;

-- 3) 小程序账号配置改挂新菜单
UPDATE `sys_list_config`
SET `menu_code` = 'system_users_miniapp',
    `remark` = '系统设置-小程序账号列表（按注册来源收窄，独立页面）',
    `updated_at` = CURRENT_TIMESTAMP
WHERE `id` = 1018
  AND `resource_code` = 'system-users-miniapp'
  AND `deleted` = 0;

-- 4) 用户管理页帮助去掉「两个页签的分工」段（\n 分三段，前端按 pre-line 渲染换行）
UPDATE `sys_list_config`
SET `page_json` = JSON_SET(
        COALESCE(`page_json`, '{}'),
        '$.description',
        '这里维护能在后台登录的账号：按组织与部门收窄，可新增、导入、重置密码、分配角色。微信小程序自助注册的账号没有后台口令，在「小程序账号」页单独维护，只能改资料、启停用或注销。\n左侧组织与部门树：选中组织看该组织（含下级组织）的全部账号；选中部门会连带它下面各级子部门的账号；「未分配部门」只列没有挂部门的账号。换组织/部门后列表自动回到第一页。\n注销的后果：注销会删除账号、角色分配与注册凭证，不可恢复；账号关联的业务档案保留，但会解除归属，微信绑定需要重新注册。启用中的账号要先停用才能注销。'
    ),
    `updated_at` = CURRENT_TIMESTAMP
WHERE `id` = 1
  AND `resource_code` = 'system-users'
  AND `deleted` = 0;
