-- ============================================================================
-- V164：操作日志 / 系统参数两个零代码列表页改为「菜单驱动」
--
-- 背景：前端新增组件白名单注册表与兜底分发路由（MenuDrivenPage），
--       菜单节点的 component 改为注册键，props_json 承载组件参数。
--       本脚本把两个纯配置页先纳入该机制，验证通过后再逐步迁移其它页面。
--
-- 口径：
--   1) component = configurable-list（前端注册表里的「通用配置化列表页」）；
--   2) props_json = {"resourceCode":"..."}，指向 sys_list_config.resource_code；
--   3) 与前端 platform-routes.ts 移除这两条静态路由同一版本发布；
--   4) 双轨对应：cornerstone-core/src/main/resources/cornerstone/migration/
--      V153__menu_driven_configurable_list_pages.sql
--
-- 兼容自查：纯 DML；按 menu_code + menu_type 幂等 UPDATE，整脚本重放结果一致。
-- ============================================================================
UPDATE `sys_menu`
SET `component` = 'configurable-list',
    `props_json` = '{"resourceCode":"system-operlogs"}'
WHERE `menu_code` = 'system_oper_log'
  AND `menu_type` = 'menu'
  AND `deleted` = 0;

UPDATE `sys_menu`
SET `component` = 'configurable-list',
    `props_json` = '{"resourceCode":"system-configs"}'
WHERE `menu_code` = 'system_config'
  AND `menu_type` = 'menu'
  AND `deleted` = 0;
