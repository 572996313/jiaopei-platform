-- ===========================================================================
-- V194：补齐工作台种子卡片副标题说明（兼容已执行过旧版 V193 的库）
--
-- 背景：V193 新增了教培默认工作台的卡片种子；卡片副标题 settings.description
--   随后补齐为卡片标题下的口径说明。新库 V193 已含说明，本脚本对已落库的
--   种子行做等值更新，保证升级库与新库的卡片配置口径一致。
--
-- 生产兼容自查：纯 DML；按 id + workbench_id 定向 UPDATE，整脚本重放结果一致；
--   无 DDL / CTE / 窗口函数 / JSON_TABLE / IF() / MariaDB 方言。
-- ===========================================================================

UPDATE `sys_workbench_card`
SET `config_json` = '{"settings":{"description":"今日日课表总条数，按当前机构与校区范围统计"},"data":{"mode":"adapter","adapter":"education-stat-lessons","params":{"date":"{{today}}"}},"entry":{"to":"/schedule","query":{"tab":"management","date":"{{today}}"}}}'
WHERE `id` = 1 AND `workbench_id` = 1 AND `deleted` = 0;

UPDATE `sys_workbench_card`
SET `config_json` = '{"settings":{"description":"尚未完成点名的课次，优先处理"},"data":{"mode":"adapter","adapter":"education-stat-pending","params":{"date":"{{today}}"}},"entry":{"to":"/schedule","query":{"tab":"management","focus":"pending","date":"{{today}}"}}}'
WHERE `id` = 2 AND `workbench_id` = 1 AND `deleted` = 0;

UPDATE `sys_workbench_card`
SET `config_json` = '{"settings":{"description":"点名已覆盖应到学员，可以直接结课"},"data":{"mode":"adapter","adapter":"education-stat-ready-complete","params":{"date":"{{today}}"}},"entry":{"to":"/schedule","query":{"tab":"management","focus":"completed","date":"{{today}}"}}}'
WHERE `id` = 3 AND `workbench_id` = 1 AND `deleted` = 0;

UPDATE `sys_workbench_card`
SET `config_json` = '{"settings":{"description":"按时间顺序的第一节待执行课次"},"data":{"mode":"adapter","adapter":"education-stat-next-lesson","params":{"date":"{{today}}"}},"entry":{"to":"/schedule","query":{"tab":"management","date":"{{today}}"}}}'
WHERE `id` = 4 AND `workbench_id` = 1 AND `deleted` = 0;

UPDATE `sys_workbench_card`
SET `config_json` = '{"settings":{"description":"待点名、待结课与变动提醒收敛成的待办清单，点条目直接进课表"},"data":{"mode":"adapter","adapter":"education-today-queue","params":{"date":"{{today}}","limit":5}},"entry":{"label":"打开课表与点名","to":"/schedule","query":{"tab":"management","date":"{{today}}"}}}'
WHERE `id` = 5 AND `workbench_id` = 1 AND `deleted` = 0;

UPDATE `sys_workbench_card`
SET `config_json` = '{"settings":{"description":"未完成点名的课次会优先出现在这里"},"data":{"mode":"adapter","adapter":"education-attendance-pending","params":{"date":"{{today}}","limit":4}},"entry":{"label":"去处理","to":"/schedule","query":{"tab":"management","focus":"pending","date":"{{today}}"}}}'
WHERE `id` = 6 AND `workbench_id` = 1 AND `deleted` = 0;

UPDATE `sys_workbench_card`
SET `config_json` = '{"settings":{"description":"备注、缺学员点名与停课提示都会收敛到这里"},"data":{"mode":"adapter","adapter":"education-attendance-reminder","params":{"date":"{{today}}","limit":4}},"entry":{"label":"查看","to":"/schedule","query":{"tab":"management","focus":"reminders","date":"{{today}}"}}}'
WHERE `id` = 7 AND `workbench_id` = 1 AND `deleted` = 0;

UPDATE `sys_workbench_card`
SET `config_json` = '{"settings":{"description":"按时间顺序快速回看今日每节课的状态与点名进度"},"data":{"mode":"adapter","adapter":"education-lesson-rhythm","params":{"date":"{{today}}"}},"entry":{"label":"打开日课表","to":"/schedule","query":{"tab":"timetable","date":"{{today}}"}}}'
WHERE `id` = 8 AND `workbench_id` = 1 AND `deleted` = 0;

UPDATE `sys_workbench_card`
SET `config_json` = '{"settings":{"description":"当前机构与校区的班级、教师、学员和教室数量"},"data":{"mode":"adapter","adapter":"education-resource-summary","params":{}}}'
WHERE `id` = 9 AND `workbench_id` = 1 AND `deleted` = 0;

UPDATE `sys_workbench_card`
SET `config_json` = '{"settings":{"description":"常用页面直达入口","items":[{"label":"课表与点名","hint":"点名、结课、日周课表","to":"/schedule"},{"label":"分班与名册","hint":"新增入班即报名，可记录来源渠道","to":"/class-roster"},{"label":"学员档案","hint":"录入与维护学员本身、家长联系人","to":"/students"},{"label":"班级档案","hint":"维护班级主档与任课教师","to":"/classes"},{"label":"教师档案","hint":"维护教师基础信息和所属校区","to":"/teachers"}]},"data":{"mode":"none"}}'
WHERE `id` = 10 AND `workbench_id` = 1 AND `deleted` = 0;
