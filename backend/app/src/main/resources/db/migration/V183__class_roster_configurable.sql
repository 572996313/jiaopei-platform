-- ============================================================================
-- V183：「分班与名册」改为「配置化列表 + 薄宿主」
--
-- 背景：分班与名册页原来整页手写（FilterBar + el-table + 弹窗），列/查询/按钮都散在
--       .vue 里，与班级档案的配置化口径不一致。后端 /education/class-students/page
--       早已是 PageResult + conditions + 排序白名单，具备低代码条件；本次把页面壳收薄，
--       列/查询/动作全部落进 sys_list_config，表单落进 sys_form_config。
--
-- 低代码侧配套（本脚本之外）：
--   1) 查询区新增 type=custom + #query-<modelKey> 插槽，承接班级/学员远程搜索下拉；
--   2) ClassStudentView 增加课程名/班型名，表格不再需要宿主加载课程/班型做映射；
--   3) ConfigurableCrudPage 支持 initialQuery / applyQuery，承接 ?classId= / ?studentId= 深链。
--
-- 落库内容：
--   1) 列表配置 1024（resource_code=education-class-roster，分页接口 /education/class-students/page）；
--   2) 弹窗表单 101036（education-class-roster:dialog）。
--
-- 菜单 133（education_class_roster）仍指向静态路由 education/ClassRosterView：导入向导、
-- 联系人抽屉、帮助弹窗和两个自定义查询控件留在宿主 .vue，所以本脚本不改菜单节点，
-- 已授权角色无需重新授权。
--
-- 归属：分班名册是教培业务资源，列表/表单配置只种在 app 侧，不进核心
--   cornerstone/migration（ExternalIdVocabularyGuardTest 硬约束），故无核心双轨。
--
-- 兼容自查：纯 DML；INSERT IGNORE + 显式 id，唯一键 (resource_code, deleted)、
--   (form_key, deleted) 兜底，整脚本重放结果一致；无 DDL / CTE / 窗口函数 /
--   JSON_TABLE / IF() / PREPARE。半实施失败逐条重跑对应 INSERT 即可。
-- ============================================================================

-- 分班与名册：分页 + 条件查询；机构/校区由宿主 fixedParams 强制附加，不在 query_json
INSERT IGNORE INTO `sys_list_config`
    (`id`, `resource_code`, `resource_name`, `endpoint`, `page_size`, `menu_code`,
     `columns_json`, `query_json`, `actions_json`, `form_json`, `page_json`, `dialog_json`,
     `crud_json`, `status`, `remark`, `deleted`)
VALUES
(1024, 'education-class-roster', '分班与名册', '/education/class-students/page', 20, 'education_class_roster',
 '[
   {"prop":"classCode","label":"班级编码","width":150,"fixed":"left","showOverflowTooltip":true},
   {"prop":"className","label":"班级名称","minWidth":180,"fixed":"left","showOverflowTooltip":true},
   {"prop":"studentName","label":"学员姓名","width":120},
   {"prop":"studentNo","label":"学号","width":150,"showOverflowTooltip":true},
   {"prop":"courseName","label":"课程","minWidth":140,"showOverflowTooltip":true,"emptyText":"未绑定课程"},
   {"prop":"classTypeName","label":"班型","width":120,"showOverflowTooltip":true,"emptyText":"未绑定班型"},
   {"prop":"status","label":"状态","width":100,"type":"map","emptyText":"-","sortable":true,"valueMap":{"active":"在班","quit":"退班","graduated":"结业","reserved":"预占","suspended":"停班","left":"已离班"},"tagTypeMap":{"active":"success","quit":"info","graduated":"success","reserved":"warning","suspended":"warning","left":"info"}},
   {"prop":"channel","label":"来源渠道","width":130,"type":"dict","dictType":"enrollment_channel","sortable":true},
   {"prop":"joinedAt","label":"入班日期","width":130,"sortable":true},
   {"prop":"leftAt","label":"离班日期","width":130,"sortable":true},
   {"prop":"remark","label":"备注","minWidth":180,"showOverflowTooltip":true,"sortable":true}
 ]',
 '[
   {"field":"classId","label":"班级","type":"custom","operator":"eq"},
   {"field":"studentId","label":"学员","type":"custom","operator":"eq"},
   {"field":"studentName","label":"姓名模糊","type":"input","operator":"contains","placeholder":"输入姓名片段"},
   {"field":"status","label":"学员状态","type":"select","operator":"eq","placeholder":"全部状态","options":[{"label":"在班","value":"active"},{"label":"退班","value":"quit"},{"label":"结业","value":"graduated"},{"label":"预占","value":"reserved"},{"label":"停班","value":"suspended"},{"label":"已离班","value":"left"}]},
   {"field":"channel","label":"来源渠道","type":"dict-select","dictType":"enrollment_channel","operator":"in","placeholder":"全部渠道"},
   {"field":"joinedAt","label":"入班日期","type":"daterange"}
 ]',
 '[
   {"action":"roster-create","label":"新增入班","position":"toolbar","buttonType":"primary","permission":"education:class:write","actionType":"create"},
   {"action":"roster-import","label":"批量分班","position":"toolbar","permission":"education:class:write","actionType":"custom"},
   {"action":"roster-help","label":"帮助","position":"toolbar","actionType":"custom"},
   {"action":"roster-parent","label":"联系人","position":"toolbar","selectionMode":"single","actionType":"custom"},
   {"action":"roster-remove","label":"移除","position":"toolbar","selectionMode":"single","buttonType":"danger","permission":"education:class:write","actionType":"delete"}
 ]',
 NULL,
 '{"paged":true,"rowKey":"id","displayField":"studentName","selectable":true,"queryConditions":true,"defaultSort":[{"field":"joinedAt","order":"desc"}],"emptyText":"当前筛选范围下暂无班级学员关系。"}',
 '{"formKey":"education-class-roster:dialog","width":"520px","createTitle":"新增入班关系","submitText":"提交入班","cancelText":"取消","createMessage":"入班关系已新增","reloadAfterSubmit":true}',
 NULL,
 'active', '分班与名册列表（配置化，工具栏动作 + 联系人抽屉）', 0);

-- 新增入班弹窗；班级/学员两个远程搜索下拉由宿主 #field-* 插槽渲染
INSERT IGNORE INTO `sys_form_config`
    (`id`, `form_key`, `form_name`, `group_name`, `resource_code`, `mode`, `container`,
     `config_json`, `submit_permission`, `status`, `sort_no`, `remark`, `deleted`)
VALUES
(101036, 'education-class-roster:dialog', '新增入班关系', '列表弹窗', 'education-class-roster',
 'dialog', 'dialog',
 '{
   "labelWidth": "auto",
   "labelPosition": "top",
   "gridColumns": 1,
   "fields": [
     {"field":"classId","label":"入班班级","type":"custom","required":true},
     {"field":"studentId","label":"学员","type":"custom","required":true},
     {"field":"status","label":"状态","type":"select","defaultValue":"active","options":[{"label":"在班","value":"active"},{"label":"退班","value":"quit"},{"label":"结业","value":"graduated"},{"label":"预占","value":"reserved"}]},
     {"field":"channel","label":"来源渠道","type":"dict-select","dictType":"enrollment_channel","placeholder":"选择报名渠道（选填）"},
     {"field":"joinedAt","label":"入班日期","type":"date"},
     {"field":"leftAt","label":"离班日期","type":"date"},
     {"field":"remark","label":"备注","type":"textarea","rows":3,"maxlength":500,"placeholder":"补充关系说明"}
   ]
 }',
 'education:class:write', 'active', 0, '分班与名册-新增入班弹窗', 0);
