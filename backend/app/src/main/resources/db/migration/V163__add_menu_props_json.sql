-- ============================================================================
-- V163：菜单节点新增「前端组件参数」列（props_json）
--
-- 背景：sys_menu.component 从历史上的「组件路径」（前端从未读取）改为
--       「前端组件注册键」。页面组件需要参数时（如通用列表页的列表资源编码），
--       统一存在 props_json，由「菜单管理」按所选组件的注册表动态渲染输入项。
--
-- 口径：
--   1) props_json 存 JSON 对象，键值均为字符串；NULL 表示没有参数；
--   2) 后端只校验它是 JSON 对象，不认识具体键（键由前端组件注册表定义）；
--   3) 双轨对应：cornerstone-core/src/main/resources/cornerstone/migration/
--      V152__add_menu_props_json.sql
--
-- 兼容自查：纯 DDL；ADD COLUMN 带中文 COMMENT 与显式 COLLATE，MySQL 8.x 可直接执行。
-- ============================================================================
ALTER TABLE `sys_menu`
    ADD COLUMN `props_json` varchar(1000) COLLATE utf8mb4_unicode_ci DEFAULT NULL
        COMMENT '前端组件参数(JSON对象,由菜单所选组件的注册表定义)' AFTER `component`;
