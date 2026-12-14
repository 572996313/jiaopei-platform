-- ============================================================================
-- V182：班级档案列表把「档案 / 编辑 / 删除」收进工具栏
--
-- 背景：V181 把班级档案改成「配置化列表 + 档案抽屉」后，三个行内按钮仍挤在操作列，
--       行宽被吃掉、操作列也要按按钮文案估宽。这里统一改成工具栏动作：
--       勾选一行后从顶部工具栏执行，表格不再渲染操作列。
--       勾选是工具栏动作的前提，故 page_json 打开 selectable。
--
-- 落库内容：更新列表配置 1017（resource_code=education-classes）的 actions_json / page_json。
--
-- 兼容自查：纯 DML；按 resource_code 定位、重复执行结果一致（同值覆盖）；
--   无 DDL / CTE / 窗口函数 / JSON_TABLE / IF() / PREPARE。V181 已上线环境直接执行本脚本即可，
--   新环境 V181 → V182 顺序执行，最终结果一致。
-- ============================================================================

UPDATE `sys_list_config`
SET `actions_json` = '[
      {"action":"class-create","label":"新增班级","position":"toolbar","buttonType":"primary","permission":"education:class:write","actionType":"create"},
      {"action":"class-import","label":"导入班级","position":"toolbar","permission":"education:class:write","actionType":"custom"},
      {"action":"class-profile","label":"档案","position":"toolbar","selectionMode":"single","actionType":"custom"},
      {"action":"class-edit","label":"编辑","position":"toolbar","selectionMode":"single","buttonType":"primary","permission":"education:class:write","actionType":"edit"},
      {"action":"class-delete","label":"删除","position":"toolbar","selectionMode":"single","buttonType":"danger","permission":"education:class:write","actionType":"delete"}
    ]',
    `page_json` = '{"paged":true,"rowKey":"id","displayField":"className","selectable":true,"queryConditions":true,"defaultSort":[{"field":"classCode","order":"asc"}],"emptyText":"当前筛选范围下暂无班级，点击「新增班级」录入。","description":"班级档案只管「这个班是怎么搭的」——班型、课程、容量、任课教师；入班、退班和家长联系人在「分班与名册」。列表按顶部横幅的校区范围收窄；勾选一行后从工具栏打开「档案」看主档风险与任课教师。课时目标按周或按月录入，按月由后端按「每月节数 × 12 ÷ 52」换算成每周节数；整班总课时只用于课时进度，不参与每周应排节数的计算。"}',
    `remark` = '班级档案列表（配置化，工具栏动作 + 档案抽屉）'
WHERE `resource_code` = 'education-classes'
  AND `deleted` = 0;
