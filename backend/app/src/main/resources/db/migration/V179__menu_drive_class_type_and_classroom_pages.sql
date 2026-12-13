-- ============================================================================
-- V179：班型档案 / 教室管理改为「菜单驱动」
--
-- 背景：两页已是通用配置化列表（resource_code=education-class-types /
--       organization-classrooms），但仍保留专用 .vue 与静态路由。本脚本把菜单
--       节点切到前端注册表里的「通用配置化列表页」，与系统参数/操作日志/文件管理一致；
--       页面配置装不下的部分（机构/校区范围 fixedParams、CodeInput、人数区间校验、
--       保存后跟随校区）迁到模块导出的资源页定义（classTypeDefinition / classroomDefinition），
--       由 ConfigurableListPage 按 resourceCode 查表补齐，底座不认识具体业务。
--
-- 落库内容：
--   1) 菜单节点 137（班型档案）component=configurable-list，props_json 指向 education-class-types；
--   2) 菜单节点 131（教室管理）component=configurable-list，props_json 指向 organization-classrooms；
--   3) 两页的列/按钮/表单早已在 V135/V136 种好，actionType 也已齐全（create/edit/delete），本脚本不再动。
--
-- 口径：菜单 path 不变（/class-types、/classrooms），已授权角色无需重新授权；
--       静态路由移除后，path 走兜底路由 MenuDrivenPage 按已授权菜单树命中并渲染。
--
-- 兼容自查：纯 DML；UPDATE 按 menu_code + menu_type 幂等，整脚本重放结果一致；
--          无 DDL / CTE / 窗口函数 / JSON_TABLE / IF() / PREPARE。
--          菜单编码 education_class_types / organization_classrooms 见 V87 / V81。
-- 归属：班型/教室是教培业务资源，菜单节点与列表配置只种在 app 侧，不进核心
--       cornerstone/migration（ExternalIdVocabularyGuardTest 硬约束），故本脚本无核心双轨。
-- ============================================================================

-- 班型档案（137）：切「通用配置化列表页」
UPDATE `sys_menu`
SET `component` = 'configurable-list',
    `props_json` = '{"resourceCode":"education-class-types"}'
WHERE `menu_code` = 'education_class_types'
  AND `menu_type` = 'menu'
  AND `deleted` = 0;

-- 教室管理（131）：切「通用配置化列表页」
UPDATE `sys_menu`
SET `component` = 'configurable-list',
    `props_json` = '{"resourceCode":"organization-classrooms"}'
WHERE `menu_code` = 'organization_classrooms'
  AND `menu_type` = 'menu'
  AND `deleted` = 0;
