-- ===========================================================================
-- V203：收费台账把「编辑 / 删除」收进工具栏，并下线三 sheet 的「导出收费出勤表」
--
-- 背景：V202 把收费台账改成配置化列表后，「编辑 / 删除」仍留在行内操作列。按全站口径
--       「选中一行再操作的动作优先放工具栏」，这里统一改成工具栏动作：勾选一行后从顶部
--       工具栏执行，表格操作列只留「收款 / 逐月·出勤」。勾选是工具栏动作的前提，故
--       page_json 打开 selectable。
--
-- 同时下线旧的「导出收费出勤表」（家长情况 / 收费内容 / 出勤明细三张 sheet）：并存的
-- 「导出合表」已覆盖打印场景。后端的 /export/matrix、FeeMatrixExportBuilder 与前端按钮一并移除。
--
-- 落库内容：更新列表配置 1026（resource_code=education-fee-ledgers）的 actions_json / page_json。
--
-- 兼容自查：纯 DML；按 resource_code 定位、重复执行结果一致（同值覆盖）；
--   无 DDL / CTE / 窗口函数 / JSON_TABLE / IF() / PREPARE。V202 已上线环境直接执行本脚本即可，
--   新环境 V202 → V203 顺序执行，最终结果一致。
-- ===========================================================================

UPDATE `sys_list_config`
SET `actions_json` = '[
      {"action":"fee-ledger-generate","label":"生成台账","position":"toolbar","buttonType":"primary","permission":"education:fee:write","actionType":"custom"},
      {"action":"fee-ledger-create","label":"新增台账","position":"toolbar","buttonType":"primary","permission":"education:fee:write","actionType":"custom"},
      {"action":"fee-ledger-edit","label":"编辑","position":"toolbar","selectionMode":"single","buttonType":"primary","permission":"education:fee:write","actionType":"custom"},
      {"action":"fee-ledger-delete","label":"删除","position":"toolbar","selectionMode":"single","buttonType":"danger","permission":"education:fee:write","actionType":"delete"},
      {"action":"fee-ledger-export-sheet","label":"导出合表","position":"toolbar","actionType":"custom"},
      {"action":"fee-ledger-export-detail","label":"导出明细","position":"toolbar","actionType":"custom"},
      {"action":"fee-ledger-payment","label":"收款","position":"row","buttonType":"primary","permission":"education:fee:write","actionType":"custom"},
      {"action":"fee-ledger-monthly","label":"逐月/出勤","position":"row","buttonType":"primary","permission":"education:fee:write","actionType":"custom"}
    ]',
    `page_json` = '{"paged":true,"rowKey":"id","displayField":"studentName","selectable":true,"queryConditions":false,"emptyText":"当前筛选范围下没有收费台账，点击「生成台账」按在班名册批量建账。","description":"金额口径：结余 = 实收 − 合计发生，即可退金额；未收费为负表示预收。导出合表需先选学期（班级可选），不选班级时按班级分 sheet 输出。"}',
    `remark` = '收费台账列表（配置化；建账/收款/逐月/生成与导出留在宿主；编辑/删除在工具栏按勾选行执行）'
WHERE `resource_code` = 'education-fee-ledgers'
  AND `deleted` = 0;
