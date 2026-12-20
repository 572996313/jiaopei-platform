-- ============================================================================
-- V205：角色管理列表新增「套用岗位模板」行内入口（底座侧镜像见 cornerstone-core
--       的 V180，两份 DML 内容一字不差）
--
-- 背景：角色建好后可以一键套用岗位模板（页面 + 功能 + 数据范围），
--       与「授权页面与按钮」「配置数据范围」并列，互不覆盖。
--
-- 生产兼容自查：纯 DML；直接重写 actions_json 字面量，不用 JSON_SET/JSON_SEARCH，
--   不依赖服务器 JSON 函数版本。重复执行结果一致。
-- ============================================================================

UPDATE sys_list_config
SET `actions_json` = '[{"action":"role-create","label":"新增角色","position":"toolbar","buttonType":"primary","permission":"system:role:manage","actionType":"create"},{"action":"role-edit","label":"编辑","position":"toolbar","buttonType":"primary","permission":"system:role:manage","actionType":"edit"},{"action":"role-assign-menus","label":"授权页面与按钮","position":"row","permission":"system:role:manage","actionType":"custom"},{"action":"role-apply-template","label":"套用岗位模板","position":"row","permission":"system:role:manage","actionType":"custom"},{"action":"role-data-scope","label":"配置数据范围","position":"row","permission":"system:role:manage","actionType":"custom"},{"action":"role-toggle-status","label":"启用/停用","position":"toolbar","permission":"system:role:manage","actionType":"toggle-status"},{"action":"role-advanced-csv","label":"高级视图","position":"row","permission":"system:menu:manage","actionType":"form","formKey":"system-roles:advanced-codes"}]'
WHERE `resource_code` = 'system-roles' AND `deleted` = 0;
