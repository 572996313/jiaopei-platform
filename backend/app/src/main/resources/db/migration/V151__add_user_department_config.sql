-- ============================================================================
-- V151：用户管理配置补「部门」（教培侧镜像，须与 cornerstone-core 的 V140 一字不差）
--
-- sys_user_account.department_id 由 V149 落地；用户管理是配置化页面，加字段要同时
-- 改 sys_list_config 的两段 JSON：
--   columns_json 在「机构」列（下标 2）之后插入「部门」列，直接展示用户视图里的
--                departmentName；不参与服务端排序（排序白名单没有关联列）。
--   form_json    在「机构」字段之后插入部门下拉（optionsLoader=departments），
--                选项由页面按表单里的机构切换后刷新；机构字段补回 onChange 钩子，
--                打开不同机构的用户时才能等到初始化后刷新部门选项。
--
-- 用 JSON_ARRAY_INSERT 只插入一项，其余键与顺序原样保留；JSON_SEARCH 守卫保证
-- 整脚本重放不会重复插入。
--
-- 归属：sys_list_config 是底座表，本文件须与核心侧 cornerstone/migration/V140 一字不差。
-- 生产兼容自查：纯 DML + MySQL 8 JSON 函数，无 CTE/窗口函数/IF()；UTF-8 中文在
-- JSON_OBJECT 里由连接字符集承载，Flyway 以 UTF-8 读取脚本。
-- ============================================================================

UPDATE `sys_list_config`
SET `columns_json` = JSON_ARRAY_INSERT(
        `columns_json`, '$[3]',
        JSON_OBJECT('prop', 'departmentName', 'label', '部门', 'minWidth', 140))
WHERE `resource_code` = 'system-users' AND `deleted` = 0
  AND JSON_SEARCH(`columns_json`, 'one', 'departmentName', NULL, '$[*].prop') IS NULL;

UPDATE `sys_list_config`
SET `form_json` = JSON_ARRAY_INSERT(
        `form_json`, '$.fields[1]',
        JSON_OBJECT('field', 'departmentId', 'label', '部门', 'type', 'select',
                    'gridSpan', 1, 'optionsLoader', 'departments', 'clearable', TRUE))
WHERE `resource_code` = 'system-users' AND `deleted` = 0
  AND JSON_SEARCH(`form_json`, 'one', 'departmentId', NULL, '$.fields[*].field') IS NULL;

-- 机构字段恢复 onChange 钩子：ConfigurableForm 只在字段声明了 onChange 时才在表单
-- 初始化后通知宿主，编辑不同机构的用户时要靠它把部门选项换成该机构的。
-- 下标 0 必须是 institutionId 才改；现场若调过字段顺序，宁可跳过也不要把钩子挂错字段。
UPDATE `sys_list_config`
SET `form_json` = JSON_SET(`form_json`, '$.fields[0].onChange', 'handleUserInstitutionChange')
WHERE `resource_code` = 'system-users' AND `deleted` = 0
  AND JSON_UNQUOTE(JSON_EXTRACT(`form_json`, '$.fields[0].field')) = 'institutionId';
