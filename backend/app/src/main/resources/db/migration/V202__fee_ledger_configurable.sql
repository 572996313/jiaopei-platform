-- ============================================================================
-- V202：「收费台账」改为「配置化列表 + 薄宿主」
--
-- 背景：收费台账页（/fee-ledger）原来整页手写（FilterBar + el-table + 工具栏按钮），
--       列 / 查询 / 按钮都散在 .vue 里。后端 /education/fee-ledgers/page 已是
--       PageResult，机构/校区/学期/班级/状态/关键字都是平铺参数，本次把页面壳收薄：
--       列、查询、动作全部落进 sys_list_config；建账/收款/逐月出勤/批量生成四个弹窗
--       与两个导出仍由宿主 FeeLedgerView.vue 承接（子表编辑与矩阵录入配置装不下）。
--
-- 低代码侧配套（本脚本之外）：
--   1) module-education 注册 3 个金额渲染器（feeMoney / feeUnpaid / feeBalance），
--      与页面原有 moneyText 口径一致（最多 4 位小数、未收费为负标黄、结余加粗）；
--   2) FeeLedgerView.vue 改为 ConfigurableCrudPage 薄宿主，学期/班级走 #query-* 插槽，
--      机构/校区走 crud.fixedParams；
--   3) 查询保持平铺参数（queryConditions=false）：后端 buildWrapper 只认平铺参数；
--      列一律不开 sortable——学号/姓名/班级是联表回带，金额是服务端现算，没有排序白名单；
--   4) 「导出合表」对应 /export/matrix-combined：每班一张 sheet、按学员块对齐，
--      老的三 sheet「导出收费出勤表」保留。
--
-- 菜单 144（education_fee_ledger）仍指向静态路由 education/FeeLedgerView，
-- 本次不改菜单节点，已授权角色无需重新授权。
--
-- 归属：收费台账是教培业务资源，列表配置只种在 app 侧，不进核心 cornerstone/migration。
--
-- 兼容自查：纯 DML；INSERT IGNORE + 显式 id，唯一键 (resource_code, deleted) 兜底，
--   整脚本重放结果一致；无 DDL / CTE / 窗口函数 / JSON_TABLE / IF() / PREPARE。
-- ============================================================================

INSERT IGNORE INTO `sys_list_config`
    (`id`, `resource_code`, `resource_name`, `endpoint`, `page_size`, `menu_code`,
     `columns_json`, `query_json`, `actions_json`, `form_json`, `page_json`, `dialog_json`,
     `crud_json`, `status`, `remark`, `deleted`)
VALUES
(1026, 'education-fee-ledgers', '收费台账', '/education/fee-ledgers/page', 20, 'education_fee_ledger',
 '[
   {"prop":"studentNo","label":"学号","width":130,"fixed":"left"},
   {"prop":"studentName","label":"姓名","width":110,"fixed":"left","showOverflowTooltip":true},
   {"prop":"className","label":"班级","minWidth":150,"showOverflowTooltip":true},
   {"prop":"termName","label":"学期","width":140,"showOverflowTooltip":true},
   {"prop":"receivable","label":"应收","width":132,"align":"right","renderer":"feeMoney"},
   {"prop":"paid","label":"实收","width":132,"align":"right","renderer":"feeMoney"},
   {"prop":"unpaid","label":"未收费","width":132,"align":"right","renderer":"feeUnpaid"},
   {"prop":"totalOccurrence","label":"合计发生","width":132,"align":"right","renderer":"feeMoney"},
   {"prop":"balance","label":"结余（可退）","width":140,"align":"right","renderer":"feeBalance"},
   {"prop":"status","label":"状态","width":90,"type":"map","valueMap":{"active":"在收","settled":"已结清"},"tagTypeMap":{"active":"success","settled":"info"}},
   {"prop":"remark","label":"备注","minWidth":150,"showOverflowTooltip":true}
 ]',
 '[
   {"field":"termId","label":"学期","type":"custom","operator":"eq","placeholder":"筛选学期"},
   {"field":"classId","label":"班级","type":"custom","operator":"eq"},
   {"field":"keyword","label":"关键字","type":"input","placeholder":"学号 / 姓名 / 班级名"}
 ]',
 '[
   {"action":"fee-ledger-generate","label":"生成台账","position":"toolbar","buttonType":"primary","permission":"education:fee:write","actionType":"custom"},
   {"action":"fee-ledger-create","label":"新增台账","position":"toolbar","permission":"education:fee:write","actionType":"custom"},
   {"action":"fee-ledger-export-matrix","label":"导出收费出勤表","position":"toolbar","actionType":"custom"},
   {"action":"fee-ledger-export-sheet","label":"导出合表","position":"toolbar","actionType":"custom"},
   {"action":"fee-ledger-export-detail","label":"导出明细","position":"toolbar","actionType":"custom"},
   {"action":"fee-ledger-edit","label":"编辑","position":"row","buttonType":"primary","permission":"education:fee:write","actionType":"custom"},
   {"action":"fee-ledger-payment","label":"收款","position":"row","buttonType":"primary","permission":"education:fee:write","actionType":"custom"},
   {"action":"fee-ledger-monthly","label":"逐月/出勤","position":"row","buttonType":"primary","permission":"education:fee:write","actionType":"custom"},
   {"action":"fee-ledger-delete","label":"删除","position":"row","buttonType":"danger","permission":"education:fee:write","actionType":"delete"}
 ]',
 NULL,
 '{"paged":true,"rowKey":"id","displayField":"studentName","queryConditions":false,"emptyText":"当前筛选范围下没有收费台账，点击「生成台账」按在班名册批量建账。","description":"金额口径：结余 = 实收 − 合计发生，即可退金额；未收费为负表示预收。导出收费出勤表需先选学期与班级；导出合表只需学期，不选班级时按班级分 sheet 输出。"}',
 NULL,
 NULL,
 'active', '收费台账列表（配置化；建账/收款/逐月/生成与导出留在宿主）', 0);