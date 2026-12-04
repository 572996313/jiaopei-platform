-- ============================================================================
-- V137：收费项目改为可配置列表（sys_list_config 新增一行）
--
-- 背景：收费项目是「单主表 + 数组接口」的小档案，GET /education/fee-items 直接返回数组，
--       没有 /page 分页端点，因此 page_json 配 paged=false 走全量模式：不传 page/pageSize，
--       表头排序改为 Element Plus 本地比较，隐藏分页器。
--       项目编码的 CodeInput（编号规则建议号）与「价目」多维度弹窗（FeePriceDialog）
--       配置装不下，保留在宿主页面（前者走 #field-itemCode 插槽，后者走 custom 动作）。
--
-- 归属：收费项目属于教培业务资源（收费项目/计费方式/价目/台账），只种在 app 侧迁移，
--       不进底座 cornerstone/migration（ExternalIdVocabularyGuardTest 硬约束）。
--
-- 兼容自查：纯 DML，无 DDL、无 CTE/窗口函数/IF()/PREPARE；INSERT IGNORE + 显式 id，
--          唯一键 (resource_code, deleted)，整脚本重放结果一致。
--          id 取 1013：接在 1012（教室管理）之后顺延。
-- ============================================================================

INSERT IGNORE INTO `sys_list_config`
    (`id`, `resource_code`, `resource_name`, `endpoint`, `page_size`,
     `columns_json`, `query_json`, `actions_json`, `form_json`, `page_json`, `dialog_json`,
     `status`, `remark`, `deleted`)
VALUES
(1013, 'education-fee-items', '收费项目', '/education/fee-items', 20,
 '[
   {"prop":"itemCode","label":"项目编码","width":160,"fixed":"left","sortable":true},
   {"prop":"itemName","label":"项目名称","minWidth":180,"fixed":"left","showOverflowTooltip":true,"sortable":true},
   {"prop":"billingMode","label":"计费方式","width":120,"type":"map","valueMap":{"monthly":"按月","daily":"按天"},"sortable":true},
   {"prop":"sortNo","label":"排序号","width":100,"align":"right","sortable":true},
   {"prop":"status","label":"状态","width":100,"type":"dict","dictType":"common_status","tagTypeMap":{"active":"success","disabled":"info"},"sortable":true},
   {"prop":"remark","label":"备注","minWidth":220,"showOverflowTooltip":true}
 ]',
 NULL,
 '[
   {"action":"fee-item-create","label":"新增收费项目","position":"toolbar","buttonType":"primary","permission":"education:fee:config:write","actionType":"create"},
   {"action":"fee-item-edit","label":"编辑","position":"row","buttonType":"primary","permission":"education:fee:config:write","actionType":"edit"},
   {"action":"fee-item-price","label":"价目","position":"row","buttonType":"primary","permission":"education:fee:config:write","actionType":"custom"},
   {"action":"fee-item-delete","label":"删除","position":"row","buttonType":"danger","permission":"education:fee:config:write","actionType":"delete"}
 ]',
 '{
   "labelWidth": "auto",
   "labelPosition": "top",
   "gridColumns": 1,
   "fields": [
     {"field":"itemCode","label":"项目编码","type":"custom"},
     {"field":"itemName","label":"项目名称","type":"input","required":true,"maxlength":64,"placeholder":"如：保教费、伙食费"},
     {"field":"billingMode","label":"计费方式","type":"select","required":true,"defaultValue":"monthly","options":[{"label":"按月（月标准 × 月份系数）","value":"monthly"},{"label":"按天（出勤天数 × 日标准）","value":"daily"}]},
     {"field":"sortNo","label":"排序号","type":"number","defaultValue":10,"min":0},
     {"field":"status","label":"状态","type":"select","defaultValue":"active","options":[{"label":"启用","value":"active"},{"label":"停用","value":"disabled"}]},
     {"field":"remark","label":"备注","type":"textarea","rows":2}
   ]
 }',
 '{"paged":false,"emptyText":"当前机构还没有收费项目，点击「新增收费项目」录入。","description":"排序号决定导出矩阵块内的项目行序。停用后生成台账不再自动建这一行，已建台账不受影响。"}',
 '{
   "width": "560px",
   "createTitle": "新增收费项目",
   "editTitle": "编辑收费项目",
   "submitText": "保存",
   "cancelText": "取消",
   "createMessage": "收费项目已新增",
   "updateMessage": "收费项目已更新"
 }',
 'active', '教务-收费项目列表（配置化/全量模式）', 0);
