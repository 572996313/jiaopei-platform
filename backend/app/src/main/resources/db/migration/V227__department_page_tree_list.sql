-- ============================================================================
-- V227：部门管理页切换通用左树模板（org-tree-list 退役）
--
-- 背景：tree-list（左树 + 配置化列表）落地后，部门管理是第一个迁移对象。
--       旧模板 org-tree-list 的存在理由是部门弹窗里两个自定义控件（上级部门树选、
--       负责人选）只有宿主页装得下；type=custom 字段支持按 field.control 查
--       表单控件注册表、字段支持 clearsOn 联动清空后，宿主 DepartmentManagementPage
--       整页退役，菜单改绑 tree-list，前端组件下拉少一个选项。
--
-- 落库内容：
--   1) 菜单行（唯一使用方 system_department）component 翻到 tree-list 并补全
--      props：左树=system-organizations（通用列表资源，V224 已切 /list 端点），
--      选中节点经 institutionId 下发给右侧部门列表（沿用手写 /organizations/
--      departments/tree 端点的既有入参），跟随顶栏机构芯片；
--   2) 弹窗表单两个 type=custom 字段声明注册表控件与 clearsOn：
--      parentId → departmentParentTree、leaderUserId → departmentLeaderSelect，
--      换「所属组织」时两字段自动清空（原来由宿主 onFieldChange 承担）。
--      按 field 名 JSON_SEARCH 定位、JSON_SET 增量写入，字段顺序无关，可重复执行；
--   3) 保存/提交链路不变：crud_json(rest base /organizations/departments)、
--      sys_form_config 的 submit.payload、submit_feature_keys 均沿用，无 DDL。
--
-- 配套前端（同批）：ConfigurableForm 支持 field.control 注册表控件与 clearsOn；
--   FormControls/registry.ts 内置 departmentParentTree / departmentLeaderSelect
--   （控件代码自 views/system/ 平移）；org-tree-list 注册条目删除。
--
-- 归属：菜单与表单都是底座持有的行，本文件须与核心侧
--   cornerstone-core/src/main/resources/cornerstone/migration/V194__department_page_tree_list.sql
--   的 SQL 内容一字不差。
--
-- 权限提示：左树改走 system-organizations 通用列表资源后，该资源按功能绑定放行
--   （默认绑组织架构页功能）。只有部门管理、没有组织架构功能的角色会看到
--   「左树加载失败或无权限查看」，需在「页面功能」维护页把 system-organizations
--   资源勾给该角色的功能（预设角色两者都有，不受影响）。
--
-- 生产兼容自查：纯 DML；menu UPDATE 按 component 命中幂等，form UPDATE 按
--   form_key 命中、JSON_SET 同值重放结果一致，且 WHERE 有 JSON_SEARCH 非空护栏
--   （字段被改名时不误伤 config_json）；无 DDL/CTE/窗口函数/IF()/PREPARE。
--   JSON_SEARCH/JSON_SET 为 MySQL 8 原生函数（V191 已有 JSON_SET 先例）。
-- ============================================================================

UPDATE `sys_menu`
SET `component` = 'tree-list',
    `props_json` = '{"resourceCode":"system-departments","treeResourceCode":"system-organizations","treeParamKey":"institutionId","treeTitle":"组织","treeFollowInstitution":"true"}'
WHERE `component` = 'org-tree-list'
  AND `deleted` = 0;

UPDATE `sys_form_config`
SET `config_json` = JSON_SET(
        `config_json`,
        REPLACE(JSON_UNQUOTE(JSON_SEARCH(`config_json`, 'one', 'parentId', NULL, '$.fields[*].field')), '$.field', '$.control'),
        'departmentParentTree',
        REPLACE(JSON_UNQUOTE(JSON_SEARCH(`config_json`, 'one', 'leaderUserId', NULL, '$.fields[*].field')), '$.field', '$.control'),
        'departmentLeaderSelect',
        REPLACE(JSON_UNQUOTE(JSON_SEARCH(`config_json`, 'one', 'parentId', NULL, '$.fields[*].field')), '$.field', '$.clearsOn'),
        CAST('["institutionId"]' AS JSON),
        REPLACE(JSON_UNQUOTE(JSON_SEARCH(`config_json`, 'one', 'leaderUserId', NULL, '$.fields[*].field')), '$.field', '$.clearsOn'),
        CAST('["institutionId"]' AS JSON)
    )
WHERE `form_key` = 'system-departments:dialog'
  AND `deleted` = 0
  AND JSON_UNQUOTE(JSON_SEARCH(`config_json`, 'one', 'parentId', NULL, '$.fields[*].field')) IS NOT NULL
  AND JSON_UNQUOTE(JSON_SEARCH(`config_json`, 'one', 'leaderUserId', NULL, '$.fields[*].field')) IS NOT NULL;
