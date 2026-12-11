-- ============================================================================
-- V177：组织架构页改为「树表低代码页」
--
-- 背景：列表引擎补上树表模式（page_json.tree/childrenField/defaultExpandAll）与
--       工具栏动作的勾选数量/新增预填（selectionMode/seedFromSelection）后，
--       组织架构可以交给 sys_list_config + sys_form_config 驱动；宿主只保留
--       上级组织树选择控件，以及删除当前机构后的 store 刷新。
--
-- 落库内容：
--   1) 菜单节点 29 改为 configurable-list，props_json 指向 system-organizations；
--   2) 列表配置 1021（全量树表、勾选行、四个工具栏动作）；
--   3) 弹窗表单 101032（parentId 走 #field-parentId 自定义插槽）。
--
-- 归属：组织是底座能力，本文件须与核心侧
--   cornerstone-core/src/main/resources/cornerstone/migration/V165__organization_management_configurable.sql
--   的 SQL 内容一字不差。
--
-- 生产兼容自查：纯 DML；UPDATE 按 menu_code + menu_type 幂等；INSERT IGNORE + 显式 id，
--   唯一键 (resource_code, deleted)、(form_key, deleted) 兜底；无 DDL/CTE/窗口函数/
--   JSON_TABLE/IF()/PREPARE。半实施失败逐条重跑对应语句即可。
-- ============================================================================
UPDATE `sys_menu`
SET `component` = 'configurable-list',
    `props_json` = '{"resourceCode":"system-organizations"}'
WHERE `menu_code` = 'system_organization'
  AND `menu_type` = 'menu'
  AND `deleted` = 0;

-- 组织架构列表（全量树表模式，接口直接返回嵌套 children）
INSERT IGNORE INTO `sys_list_config`
    (`id`, `resource_code`, `resource_name`, `endpoint`, `page_size`, `menu_code`,
     `columns_json`, `query_json`, `actions_json`, `form_json`, `page_json`, `dialog_json`,
     `crud_json`, `status`, `remark`, `deleted`)
VALUES
(1021, 'system-organizations', '组织架构', '/organizations/institutions/tree', 20, 'system_organization',
 '[
   {"prop":"orgName","label":"组织名称","minWidth":220,"fixed":"left","showOverflowTooltip":true},
   {"prop":"orgCode","label":"组织编码","width":160},
   {"prop":"orgType","label":"类型","width":100,"type":"map","valueMap":{"GROUP":"集团","COMPANY":"企业","BRANCH":"分支机构"}},
   {"prop":"orgLevel","label":"层级","width":80},
   {"prop":"sortNo","label":"排序","width":80},
   {"prop":"status","label":"状态","width":100,"type":"map","valueMap":{"draft":"草稿","active":"启用","disabled":"停用"},"tagTypeMap":{"active":"success","disabled":"info"}},
   {"prop":"remark","label":"备注","minWidth":180}
 ]',
 '[]',
 '[
   {"action":"org-create-root","label":"新增顶级组织","position":"toolbar","buttonType":"primary","permission":"tenant:write","actionType":"create","formKey":"system-organizations:dialog"},
   {"action":"org-create-child","label":"新增下级","position":"toolbar","permission":"tenant:write","actionType":"create","formKey":"system-organizations:dialog","selectionMode":"single","seedFromSelection":{"parentId":"id","orgType":"orgType"}},
   {"action":"org-edit","label":"编辑","position":"toolbar","permission":"tenant:write","actionType":"edit","formKey":"system-organizations:dialog"},
   {"action":"org-delete","label":"删除","position":"toolbar","buttonType":"danger","permission":"tenant:write","actionType":"delete","selectionMode":"single","confirmTitle":"删除组织","confirmMessage":"确定删除组织「{name}」吗？有下级组织、部门、用户或业务数据时会被拒绝。"}
 ]',
 NULL,
 '{"paged":false,"tree":true,"childrenField":"children","defaultExpandAll":true,"rowKey":"id","displayField":"orgName","selectable":true,"emptyText":"暂无组织","description":"组织即企业层级：顶级组织是集团或独立企业，下级可以是子公司、分公司。改上级会整棵子树一起移动，层级与路径自动重算；上级不能选自己或自己的下级。组织树只允许平台管理员维护，删除前会检查下级、部门、用户与业务数据。"}',
 '{"formKey":"system-organizations:dialog","width":"720px","createTitle":"新增组织","editTitle":"编辑组织","submitText":"保存","cancelText":"取消","createMessage":"组织已创建","updateMessage":"组织已保存","reloadAfterSubmit":true}',
 '{"api":{"mode":"rest","base":"/organizations/institutions"},"payload":{"create":{"fields":["orgCode","orgName","parentId","orgType","sortNo","status","contactName","contactPhone","address","remark"],"trim":["orgCode","orgName","contactName","contactPhone","address","remark"],"emptyToNull":["orgCode","parentId","contactName","contactPhone","address","remark"]},"update":{"fields":["orgName","parentId","orgType","sortNo","status","contactName","contactPhone","address","remark"],"trim":["orgName","contactName","contactPhone","address","remark"],"emptyToNull":["parentId","contactName","contactPhone","address","remark"]}}}',
 'active', '组织架构页（树表/全量模式）', 0);

-- 组织新增/编辑弹窗；parentId 由宿主的 OrganizationParentSelect 提供树形选择
INSERT IGNORE INTO `sys_form_config`
    (`id`, `form_key`, `form_name`, `group_name`, `resource_code`, `mode`, `container`,
     `config_json`, `submit_permission`, `status`, `sort_no`, `remark`, `deleted`)
VALUES
(101032, 'system-organizations:dialog', '组织新增/编辑', '系统设置', 'system-organizations',
 'dialog', 'dialog',
 '{
   "labelWidth": "auto",
   "labelPosition": "top",
   "gridColumns": 2,
   "fields": [
     {"field":"parentId","label":"上级组织","type":"custom","defaultValue":null,"placeholder":"不选则为顶级组织"},
     {"field":"orgName","label":"组织名称","type":"input","required":true,"maxlength":128,"placeholder":"请输入组织名称"},
     {"field":"orgCode","label":"组织编码","type":"input","disabledOn":["edit"],"maxlength":64,"placeholder":"留空自动生成"},
     {"field":"orgType","label":"组织类型","type":"select","defaultValue":"COMPANY","options":[{"label":"集团","value":"GROUP"},{"label":"企业","value":"COMPANY"},{"label":"分支机构","value":"BRANCH"}]},
     {"field":"sortNo","label":"排序","type":"number","defaultValue":0,"min":0,"max":99999},
     {"field":"status","label":"状态","type":"select","defaultValue":"draft","options":[{"label":"草稿","value":"draft"},{"label":"启用","value":"active"},{"label":"停用","value":"disabled"}]},
     {"field":"contactName","label":"联系人","type":"input","maxlength":64,"placeholder":"请输入联系人"},
     {"field":"contactPhone","label":"联系电话","type":"input","maxlength":32,"placeholder":"请输入联系电话"},
     {"field":"address","label":"地址","type":"input","gridSpan":2,"maxlength":255,"placeholder":"请输入地址"},
     {"field":"remark","label":"备注","type":"textarea","gridSpan":2,"rows":3,"maxlength":500,"placeholder":"补充组织说明"}
   ]
 }',
 'tenant:write', 'active', 0, '组织架构-新增/编辑弹窗', 0);
