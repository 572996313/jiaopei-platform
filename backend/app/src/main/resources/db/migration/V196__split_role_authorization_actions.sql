-- ============================================================================
-- V196：角色管理列表把「授权页面与按钮」与「配置数据范围」拆成两个入口
--
-- 背景：两套配置互不相干（前者决定能不能做，后者决定能对哪些行做），
--       挤在一个 900px 弹窗里既拥挤又容易误保存。拆开后各用独立弹窗、
--       独立接口保存，互不覆盖。
--
-- 双胞胎脚本：底座 cornerstone-core 的 cornerstone/migration/V176__split_role_authorization_actions.sql，
--   两份 DML 内容一字不差。
--
-- 生产兼容自查：纯 DML；直接重写 actions_json 字面量，不用 JSON_SET/JSON_SEARCH，
--   不依赖服务器 JSON 函数版本。重复执行结果一致。
-- ============================================================================

UPDATE sys_list_config
SET `actions_json` = '[{"action":"role-create","label":"新增角色","position":"toolbar","buttonType":"primary","permission":"system:role:manage","actionType":"create"},{"action":"role-edit","label":"编辑","position":"toolbar","buttonType":"primary","permission":"system:role:manage","actionType":"edit"},{"action":"role-assign-menus","label":"授权页面与按钮","position":"row","permission":"system:role:manage","actionType":"custom"},{"action":"role-data-scope","label":"配置数据范围","position":"row","permission":"system:role:manage","actionType":"custom"},{"action":"role-toggle-status","label":"启用/停用","position":"toolbar","permission":"system:role:manage","actionType":"toggle-status"},{"action":"role-advanced-csv","label":"高级视图","position":"row","permission":"system:menu:manage","actionType":"form","formKey":"system-roles:advanced-codes"}]'
WHERE `resource_code` = 'system-roles' AND `deleted` = 0;
