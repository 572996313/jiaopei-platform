-- ===========================================================================
-- V193：教培默认工作台「今日教务」种子（工作台、卡片、角色绑定、配置菜单）
--
-- 背景：工作台配置化后，教培把原 DashboardView 的七块内容迁成 10 张配置卡片：
--   4 张指标卡（今日课次/待点名/待结课/下一节课）、今日执行清单、待点名课次、
--   变动提醒、今日课次节奏、范围与资源、常用入口。
--   卡片配置的 data.adapter 由 module-education 注册的取数器实现，参数中的
--   {{today}} 等占位由工作台运行时按上下文解析。
--
-- 落库内容：
--   1) 工作台 1（today-education，默认工作台）；
--   2) 卡片 1~10（sys_workbench_card）；
--   3) 三个预设角色（1/110/111）绑定该工作台（sys_workbench_role_rel）；
--   4) 菜单节点 218（工作台配置页）与按钮 219（system:workbench:manage），
--      挂在低代码配置目录 216 下，授平台管理员角色 1。
--
-- 归属：教培业务种子只放 app 侧；表结构见 app V192 / core V175。
--
-- 生产兼容自查：纯 DML；INSERT IGNORE + 显式 id，唯一键兜底，整脚本重放结果一致；
--   无 DDL / CTE / 窗口函数 / JSON_TABLE / IF() / MariaDB 方言。
-- ===========================================================================

INSERT IGNORE INTO `sys_workbench`
    (`id`, `workbench_code`, `workbench_name`, `description`, `is_default`, `status`,
     `sort_no`, `remark`, `deleted`)
VALUES
    (1, 'today-education', '今日教务', '教培默认工作台：今日课次执行、待点名与变动提醒一屏看清。',
     1, 'active', 10, '教培默认工作台', 0);

INSERT IGNORE INTO `sys_workbench_card`
    (`id`, `workbench_id`, `card_key`, `card_name`, `card_type`, `span`, `config_json`,
     `sort_no`, `status`, `remark`, `deleted`)
VALUES
    (1, 1, 'today-lessons', '今日课次', 'stat', '1',
     '{"settings":{"description":"今日日课表总条数，按当前机构与校区范围统计"},"data":{"mode":"adapter","adapter":"education-stat-lessons","params":{"date":"{{today}}"}},"entry":{"to":"/schedule","query":{"tab":"management","date":"{{today}}"}}}',
     10, 'active', '今日课次总数指标卡', 0),
    (2, 1, 'pending-attendance-stat', '待点名课次', 'stat', '1',
     '{"settings":{"description":"尚未完成点名的课次，优先处理"},"data":{"mode":"adapter","adapter":"education-stat-pending","params":{"date":"{{today}}"}},"entry":{"to":"/schedule","query":{"tab":"management","focus":"pending","date":"{{today}}"}}}',
     20, 'active', '待点名课次数指标卡', 0),
    (3, 1, 'ready-complete-stat', '待结课课次', 'stat', '1',
     '{"settings":{"description":"点名已覆盖应到学员，可以直接结课"},"data":{"mode":"adapter","adapter":"education-stat-ready-complete","params":{"date":"{{today}}"}},"entry":{"to":"/schedule","query":{"tab":"management","focus":"completed","date":"{{today}}"}}}',
     30, 'active', '点名已覆盖可结课的课次数指标卡', 0),
    (4, 1, 'next-lesson-stat', '下一节课', 'stat', '1',
     '{"settings":{"description":"按时间顺序的第一节待执行课次"},"data":{"mode":"adapter","adapter":"education-stat-next-lesson","params":{"date":"{{today}}"}},"entry":{"to":"/schedule","query":{"tab":"management","date":"{{today}}"}}}',
     40, 'active', '下一节待执行课次', 0),
    (5, 1, 'today-queue', '今日执行清单', 'list', '2',
     '{"settings":{"description":"待点名、待结课与变动提醒收敛成的待办清单，点条目直接进课表"},"data":{"mode":"adapter","adapter":"education-today-queue","params":{"date":"{{today}}","limit":5}},"entry":{"label":"打开课表与点名","to":"/schedule","query":{"tab":"management","date":"{{today}}"}}}',
     50, 'active', '今日待办课次与提醒清单', 0),
    (6, 1, 'pending-attendance', '待点名课次', 'list', '1',
     '{"settings":{"description":"未完成点名的课次会优先出现在这里"},"data":{"mode":"adapter","adapter":"education-attendance-pending","params":{"date":"{{today}}","limit":4}},"entry":{"label":"去处理","to":"/schedule","query":{"tab":"management","focus":"pending","date":"{{today}}"}}}',
     60, 'active', '未完成点名的课次列表', 0),
    (7, 1, 'attendance-reminders', '变动提醒', 'list', '1',
     '{"settings":{"description":"备注、缺学员点名与停课提示都会收敛到这里"},"data":{"mode":"adapter","adapter":"education-attendance-reminder","params":{"date":"{{today}}","limit":4}},"entry":{"label":"查看","to":"/schedule","query":{"tab":"management","focus":"reminders","date":"{{today}}"}}}',
     70, 'active', '备注、缺学员点名与课次提示', 0),
    (8, 1, 'lessons-rhythm', '今日课次节奏', 'timeline', '2',
     '{"settings":{"description":"按时间顺序快速回看今日每节课的状态与点名进度"},"data":{"mode":"adapter","adapter":"education-lesson-rhythm","params":{"date":"{{today}}"}},"entry":{"label":"打开日课表","to":"/schedule","query":{"tab":"timetable","date":"{{today}}"}}}',
     80, 'active', '按时间顺序回看今日课次执行节奏', 0),
    (9, 1, 'resourse-summary', '范围与资源', 'kv', '1',
     '{"settings":{"description":"当前机构与校区的班级、教师、学员和教室数量"},"data":{"mode":"adapter","adapter":"education-resource-summary","params":{}}}',
     90, 'active', '当前范围下的资源数量摘要', 0),
    (10, 1, 'quick-links', '常用入口', 'links', '1',
     '{"settings":{"description":"常用页面直达入口","items":[{"label":"课表与点名","hint":"点名、结课、日周课表","to":"/schedule"},{"label":"分班与名册","hint":"新增入班即报名，可记录来源渠道","to":"/class-roster"},{"label":"学员档案","hint":"录入与维护学员本身、家长联系人","to":"/students"},{"label":"班级档案","hint":"维护班级主档与任课教师","to":"/classes"},{"label":"教师档案","hint":"维护教师基础信息和所属校区","to":"/teachers"}]},"data":{"mode":"none"}}',
     100, 'active', '常用页面直达入口', 0);

INSERT IGNORE INTO `sys_workbench_role_rel`
    (`id`, `workbench_id`, `role_id`, `sort_no`, `deleted`)
VALUES
    (1, 1, 1, 10, 0),
    (2, 1, 110, 20, 0),
    (3, 1, 111, 30, 0);

INSERT IGNORE INTO `sys_menu`
    (`id`, `portal`, `parent_id`, `menu_code`, `menu_name`, `menu_type`, `path`, `component`,
     `permission_code`, `icon`, `sort_no`, `visible`, `status`, `remark`, `deleted`)
VALUES
    (218, 'admin', 216, 'system_workbenches', '工作台配置', 'menu', '/system/workbenches',
     'system/workbenches', NULL, 'Monitor', 60, 1, 'active',
     '工作台定义、卡片配置与角色绑定维护入口', 0),
    (219, 'admin', 218, 'system_workbenches_manage', '工作台配置维护', 'button', NULL, NULL,
     'system:workbench:manage', NULL, 10, 0, 'active', '工作台配置页增删改权限', 0);

INSERT IGNORE INTO `sys_role_menu` (`id`, `role_id`, `menu_id`, `deleted`) VALUES
    (7206, 1, 218, 0),
    (7207, 1, 219, 0);

UPDATE `sys_role`
SET `permission_codes` = CONCAT(`permission_codes`, ',system:workbench:manage')
WHERE `role_code` = 'PLATFORM_ADMIN'
  AND `deleted` = 0
  AND `permission_codes` IS NOT NULL
  AND `permission_codes` NOT LIKE '%system:workbench:manage%';
