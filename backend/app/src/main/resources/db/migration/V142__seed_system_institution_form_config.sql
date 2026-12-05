-- ============================================================================
-- V142：机构资料页改为可配置表单（sys_list_config 新增一行）
--
-- 背景：机构资料是单记录页（只维护当前登录账号所属机构），没有列表。本行只提供
--       form_json，页面用 ConfigurableForm 渲染字段，管理员在「列表配置 → 表单」
--       里调标题/顺序/必填/控件类型；机构数据仍由页面「保存机构资料」写入机构表。
--
-- 归属：机构资料是底座页面（sys_menu id=8, menu_code=system_institution），
--       本行须与底座基线镜像 core/migration/V131 一字不差：只写 app 这份，
--       新下游从零建库时页面会因缺少表单配置而显示「未配置表单」。
--
-- columns_json 说明：机构资料页不渲染表格，这里的列配置只在满足列表配置
--       「columnsJson 不能为空数组」的保存校验，避免管理员打开这条配置改表单时
--       被后端拒绝；query_json 允许空数组，保持 []。
--
-- 字段长度与 CurrentInstitutionUpdateRequest 的 @Size 对齐（128/64/64/32/255/500），
-- 让表单先于接口拦下超长输入。
--
-- 兼容自查：纯 DML，无 DDL、无 CTE/窗口函数/IF()/PREPARE；INSERT IGNORE + 显式 id，
--          唯一键 (resource_code, deleted)，整脚本重放结果一致。id 取 1017：
--          1004~1016 已被既有配置占用。
-- ============================================================================

INSERT IGNORE INTO `sys_list_config`
    (`id`, `resource_code`, `resource_name`, `menu_code`, `endpoint`, `page_size`,
     `columns_json`, `query_json`, `actions_json`, `form_json`, `page_json`, `dialog_json`,
     `status`, `remark`, `deleted`)
VALUES
(1017, 'system-institution', '机构资料', 'system_institution', '/system/institution/current', 20,
 '[{"prop":"name","label":"机构名称","minWidth":200}]',
 '[]',
 NULL,
 '{
   "labelPosition":"top",
   "gridColumns":2,
   "fields":[
     {"field":"id","label":"机构 ID","type":"input","disabledOn":["edit"],"placeholder":"后端返回机构 ID"},
     {"field":"orgCode","label":"机构编码","type":"input","disabledOn":["edit"],"placeholder":"后端返回机构编码"},
     {"field":"name","label":"机构名称","type":"input","required":true,"maxlength":128,"placeholder":"请输入机构名称"},
     {"field":"shortName","label":"机构简称","type":"input","maxlength":64,"placeholder":"请输入机构简称"},
     {"field":"contactName","label":"联系人","type":"input","maxlength":64,"placeholder":"请输入联系人"},
     {"field":"contactPhone","label":"联系电话","type":"input","maxlength":32,"placeholder":"请输入联系电话"},
     {"field":"status","label":"机构状态","type":"dict-select","dictType":"common_status","placeholder":"选择状态"},
     {"field":"address","label":"机构地址","type":"input","gridSpan":2,"maxlength":255,"placeholder":"请输入机构地址"},
     {"field":"remark","label":"备注","type":"textarea","gridSpan":2,"rows":3,"maxlength":500,"placeholder":"补充机构说明"}
   ]
 }',
 NULL,
 NULL,
 'active', '底座-机构资料单记录页（仅表单配置，列配置不参与本页渲染）', 0);
