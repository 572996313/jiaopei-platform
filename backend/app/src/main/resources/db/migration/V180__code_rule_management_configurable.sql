-- ============================================================================
-- V180：编号规则页改为「菜单驱动配置化列表」
--
-- 背景：编号规则是「代码登记的固定资源清单 + 每条改格式/开关」的单表页，接口
--       GET /system/code-rules 直接返回数组（全量模式），只能编辑不能增删，按
--       resourceCode upsert。列表引擎已具备全量模式、type=map 列、行内编辑与
--       自定义字段插槽，宿主只需保留「未配置用默认值预填 + 保存后失效取号缓存」。
--
-- 落库内容：
--   1) 菜单节点 138（编号规则）component=configurable-list，props_json 指向 system-code-rules；
--   2) 列表配置 1023（全量、rowKey=resourceCode、仅行内编辑）；
--   3) 弹窗表单 101034（preview 走 #field-preview 自定义插槽）。
--
-- 归属：编号规则是底座能力，本文件须与核心侧
--   cornerstone-core/src/main/resources/cornerstone/migration/V167__code_rule_management_configurable.sql
--   的 SQL 内容一字不差。
--
-- 兼容自查：纯 DML；UPDATE 按 menu_code + menu_type 幂等；INSERT IGNORE + 显式 id，
--   唯一键 (resource_code, deleted)、(form_key, deleted) 兜底；无 DDL/CTE/窗口函数/
--   JSON_TABLE/IF()/PREPARE。半实施失败逐条重跑对应语句即可。
-- ============================================================================
UPDATE `sys_menu`
SET `component` = 'configurable-list',
    `props_json` = '{"resourceCode":"system-code-rules"}'
WHERE `menu_code` = 'system_code_rules'
  AND `menu_type` = 'menu'
  AND `deleted` = 0;

-- 编号规则列表（全量数组接口，按资源码识别行）
INSERT IGNORE INTO `sys_list_config`
    (`id`, `resource_code`, `resource_name`, `endpoint`, `page_size`, `menu_code`,
     `columns_json`, `query_json`, `actions_json`, `form_json`, `page_json`, `dialog_json`,
     `crud_json`, `status`, `remark`, `deleted`)
VALUES
(1023, 'system-code-rules', '编号规则', '/system/code-rules', 20, 'system_code_rules',
 '[
   {"prop":"label","label":"编号资源","minWidth":150,"fixed":"left","showOverflowTooltip":true,"sortable":true},
   {"prop":"resourceCode","label":"资源码","minWidth":140,"sortable":true},
   {"prop":"enabled","label":"状态","width":100,"renderer":"codeRuleStatus"},
   {"prop":"prefix","label":"前缀","width":110,"sortable":true},
   {"prop":"separator","label":"分隔符","width":120,"type":"map","valueMap":{"-":"中划线 -","_":"下划线 _",".":"圆点 .","":"直接相连"}},
   {"prop":"datePattern","label":"日期段","width":120,"type":"map","valueMap":{"":"全局累加"}},
   {"prop":"serialLength","label":"序号位数","width":90,"align":"right","sortable":true},
   {"prop":"previewCode","label":"下一个号","minWidth":170,"emptyText":"-"},
   {"prop":"remark","label":"备注","minWidth":150,"showOverflowTooltip":true,"sortable":true}
 ]',
 '[]',
 '[
   {"action":"code-rule-edit","label":"编辑","position":"row","permission":"system:code-rule:manage","actionType":"edit","formKey":"system-code-rules:dialog"}
 ]',
 NULL,
 '{"paged":false,"rowKey":"resourceCode","displayField":"label","selectable":false,"emptyText":"暂无编号规则","description":"资源清单由各业务模块在代码里登记，这一页只能改格式与开关，不能新增或删除资源。启用后，该资源的新增页会自动填入建议号（可改、可重新生成）；编码始终必填。日期段决定序号多久重排一次：yyyyMMdd 每天从 001 开始，yyyy 全年累加，留空则一直累加。分隔符留空表示各段直接相连。允许断号：点了生成但没保存，那个号就空着，不回收也不补。"}',
 '{"formKey":"system-code-rules:dialog","width":"560px","editTitle":"编辑编号规则","submitText":"保存规则","cancelText":"取消","updateMessage":"编号规则已保存","reloadAfterSubmit":true}',
 NULL,
 'active', '编号规则页（全量模式，仅编辑）', 0);

-- 编号规则编辑弹窗；preview 由宿主的 CodeRulePreviewField 提供实时形态预览
INSERT IGNORE INTO `sys_form_config`
    (`id`, `form_key`, `form_name`, `group_name`, `resource_code`, `mode`, `container`,
     `config_json`, `submit_permission`, `status`, `sort_no`, `remark`, `deleted`)
VALUES
(101034, 'system-code-rules:dialog', '编号规则编辑', '系统设置', 'system-code-rules',
 'dialog', 'dialog',
 '{
   "labelWidth": "auto",
   "labelPosition": "top",
   "gridColumns": 2,
   "fields": [
     {"field":"enabled","label":"启用自动编号","type":"switch","gridSpan":2,"defaultValue":false,"tip":"开启后该资源的新增页会自动填入建议号（可改）；关闭时新增页仍须手工填编号。"},
     {"field":"prefix","label":"编号前缀","type":"input","required":true,"maxlength":16,"placeholder":"如 STU"},
     {"field":"separator","label":"段间分隔符","type":"select","defaultValue":"-","options":[{"label":"中划线 -","value":"-"},{"label":"下划线 _","value":"_"},{"label":"圆点 .","value":"."},{"label":"直接相连(不留分隔符)","value":""}]},
     {"field":"datePattern","label":"日期段格式","type":"select","defaultValue":"","options":[{"label":"不带日期段(序号全局累加)","value":""},{"label":"yyyyMMdd(每天重排)","value":"yyyyMMdd"},{"label":"yyMMdd(每天重排)","value":"yyMMdd"},{"label":"yyyyMM(每月重排)","value":"yyyyMM"},{"label":"yyMM(每月重排)","value":"yyMM"},{"label":"yyyy(每年重排)","value":"yyyy"},{"label":"yy(每年重排)","value":"yy"}]},
     {"field":"serialLength","label":"序号位数","type":"number","defaultValue":3,"min":1,"max":10},
     {"field":"preview","label":"编号形态","type":"custom","gridSpan":2},
     {"field":"remark","label":"备注","type":"textarea","gridSpan":2,"rows":2,"maxlength":500,"placeholder":"选填，如「按入学年份累加」"}
   ]
 }',
 'system:code-rule:manage', 'active', 0, '编号规则-编辑弹窗', 0);
