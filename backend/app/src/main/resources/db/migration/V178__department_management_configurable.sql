-- ============================================================================
-- V178：部门管理页改为「组织树 + 配置化列表」
--
-- 背景：部门按组织隔离，左侧组织树是范围选择器，右侧是树表列表。组织树与
--       「跨组织跳转」配置装不下，收进宿主页（前端组件键 org-tree-list）；
--       列 / 按钮 / 弹窗 / payload 全部交给 sys_list_config + sys_form_config。
--
-- 落库内容：
--   1) 菜单节点 30 改为 org-tree-list，props_json 指向 system-departments；
--   2) 列表配置 1022（全量树表、勾选行、四个工具栏动作）；
--   3) 弹窗表单 101033（parentId / leaderUserId 走宿主自定义控件）。
--
-- 归属：部门是底座能力，本文件须与核心侧
--   cornerstone-core/src/main/resources/cornerstone/migration/V166__department_management_configurable.sql
--   的 SQL 内容一字不差。
--
-- 生产兼容自查：纯 DML；UPDATE 按 menu_code + menu_type 幂等；INSERT IGNORE + 显式 id，
--   唯一键 (resource_code, deleted)、(form_key, deleted) 兜底；无 DDL/CTE/窗口函数/
--   JSON_TABLE/IF()/PREPARE。半实施失败逐条重跑对应语句即可。
-- ============================================================================
UPDATE `sys_menu`
SET `component` = 'org-tree-list',
    `props_json` = '{"resourceCode":"system-departments"}'
WHERE `menu_code` = 'system_department'
  AND `menu_type` = 'menu'
  AND `deleted` = 0;

-- 部门列表（全量树表模式，接口直接返回嵌套 children）
INSERT IGNORE INTO `sys_list_config`
    (`id`, `resource_code`, `resource_name`, `endpoint`, `page_size`, `menu_code`,
     `columns_json`, `query_json`, `actions_json`, `form_json`, `page_json`, `dialog_json`,
     `crud_json`, `status`, `remark`, `deleted`)
VALUES
(1022, 'system-departments', '部门管理', '/organizations/departments/tree', 20, 'system_department',
 '[
   {"prop":"deptName","label":"部门名称","minWidth":220,"fixed":"left","showOverflowTooltip":true},
   {"prop":"deptCode","label":"部门编码","width":160},
   {"prop":"deptLevel","label":"层级","width":80},
   {"prop":"sortNo","label":"排序","width":80},
   {"prop":"leaderName","label":"负责人","width":140,"type":"text","emptyText":"未指定","showOverflowTooltip":true},
   {"prop":"status","label":"状态","width":100,"type":"map","valueMap":{"active":"启用","disabled":"停用"},"tagTypeMap":{"active":"success","disabled":"info"}},
   {"prop":"remark","label":"备注","minWidth":180}
 ]',
 '[]',
 '[
   {"action":"dept-create-root","label":"新增顶级部门","position":"toolbar","buttonType":"primary","permission":"tenant:write","actionType":"create","formKey":"system-departments:dialog"},
   {"action":"dept-create-child","label":"新增下级","position":"toolbar","permission":"tenant:write","actionType":"create","formKey":"system-departments:dialog","selectionMode":"single","seedFromSelection":{"parentId":"id"}},
   {"action":"dept-edit","label":"编辑","position":"toolbar","permission":"tenant:write","actionType":"edit","formKey":"system-departments:dialog"},
   {"action":"dept-delete","label":"删除","position":"toolbar","buttonType":"danger","permission":"tenant:write","actionType":"delete","selectionMode":"single","confirmTitle":"删除部门","confirmMessage":"确定删除部门「{name}」吗？存在下级部门或用户时会被拒绝。"}
 ]',
 NULL,
 '{"paged":false,"tree":true,"childrenField":"children","defaultExpandAll":true,"rowKey":"id","displayField":"deptName","selectable":true,"emptyText":"暂无部门","description":"部门属于组织，按组织隔离：一个部门只属于一个组织，下级部门不能跨组织。先在左侧组织树选中要维护的组织，右侧列出该组织的部门。新增/编辑弹窗里可以直接选「所属组织」；换组织只允许没有下级部门、也没有用户挂在该部门下的空部门，换组织后上级部门与负责人会清空，需要按新组织重新选择。部门编码在同一组织内唯一。存在下级部门或部门下还有用户时不能删除，先把下级和用户移走。"}',
 '{"formKey":"system-departments:dialog","width":"720px","createTitle":"新增部门","editTitle":"编辑部门","submitText":"保存","cancelText":"取消","createMessage":"部门已创建","updateMessage":"部门已保存","reloadAfterSubmit":true}',
 '{"api":{"mode":"rest","base":"/organizations/departments"},"payload":{"create":{"fields":["institutionId","parentId","deptCode","deptName","leaderUserId","sortNo","status","remark"],"trim":["deptCode","deptName","remark"],"emptyToNull":["parentId","leaderUserId","remark"]},"update":{"fields":["institutionId","deptName","parentId","leaderUserId","sortNo","status","remark"],"trim":["deptName","remark"],"emptyToNull":["institutionId","parentId","leaderUserId","remark"]}}}',
 'active', '部门管理页（组织树 + 树表全量模式）', 0);

-- 部门新增/编辑弹窗；parentId / leaderUserId 由宿主的树选择、用户选择控件提供
INSERT IGNORE INTO `sys_form_config`
    (`id`, `form_key`, `form_name`, `group_name`, `resource_code`, `mode`, `container`,
     `config_json`, `submit_permission`, `status`, `sort_no`, `remark`, `deleted`)
VALUES
(101033, 'system-departments:dialog', '部门新增/编辑', '系统设置', 'system-departments',
 'dialog', 'dialog',
 '{
   "labelWidth": "auto",
   "labelPosition": "top",
   "gridColumns": 2,
   "fields": [
     {"field":"institutionId","label":"所属组织","type":"select","optionsLoader":"organizations","required":true,"placeholder":"选择所属组织"},
     {"field":"parentId","label":"上级部门","type":"custom","defaultValue":null,"placeholder":"不选则为顶级部门"},
     {"field":"deptName","label":"部门名称","type":"input","required":true,"maxlength":128,"placeholder":"请输入部门名称"},
     {"field":"deptCode","label":"部门编码","type":"input","required":true,"disabledOn":["edit"],"maxlength":64,"placeholder":"如 JWB、ZSB"},
     {"field":"leaderUserId","label":"负责人","type":"custom","defaultValue":null,"placeholder":"选择负责人（可空）"},
     {"field":"sortNo","label":"排序","type":"number","defaultValue":0,"min":0,"max":99999},
     {"field":"status","label":"状态","type":"select","defaultValue":"active","options":[{"label":"启用","value":"active"},{"label":"停用","value":"disabled"}]},
     {"field":"remark","label":"备注","type":"textarea","gridSpan":2,"rows":3,"maxlength":500,"placeholder":"补充部门说明"}
   ]
 }',
 'tenant:write', 'active', 0, '部门管理-新增/编辑弹窗', 0);
