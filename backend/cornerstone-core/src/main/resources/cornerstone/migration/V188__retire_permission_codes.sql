-- ============================================================================
-- V188：权限码体系退役收尾（教培侧对应 app 的 V218：DDL 一字不差；列表/表单的
--       教培与组织模块数据段只在教培轨——底座产物禁带教培名词，见词表守护测试）
--
-- 权限码迁移第③④步收尾：接口准入只认 sys_feature_api（@FeatureApi 声明），
-- 按钮显隐只认功能键，本脚本把旧码的最后痕迹从数据里清掉：
--   1) 列表按钮 actions_json 换键（老种子只有 permission，运行期迁移任务已删，
--      全新库回放由本脚本按当前生产形态一次性收敛）；
--   2) 表单提交按钮 submit_feature_keys 兜底回填（老种子只有 submit_permission）；
--   3) 角色「高级码视图」表单下线（预设权限 CSV 已退役，高级视图失去意义）；
--   4) sys_feature.legacy_permission_code 过渡列与索引删除；
--   5) sys_role.permission_codes 预设权限 CSV 列删除；
--   6) sys_menu.permission_code 数据清空（列保留，编辑链已冻结）。
--
-- 幂等护栏：数据段只在仍是旧形态（含 permission / 功能键为空）时改写——存量库升级时
-- 这些转换早已由运行期任务完成，语句不命中；全新库回放老种子后由本脚本一次收敛。
--
-- 生产兼容自查：MySQL 8 普通 DDL/DML；不用 CTE/窗口函数/IF() 函数/MariaDB 方言；
-- 无新表不涉及 COLLATE；Flyway 保证只执行一次，DDL 段不可重放（半实施失败按尾部注释续跑）。
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1) 列表按钮 actions_json 换键：permission → featureKey（与运行期迁移任务的产出一致）
--    护栏：仍含 "permission" 才改写，存量库已被任务转换过、管理员后续编辑不受影响。
-- ----------------------------------------------------------------------------

UPDATE `sys_list_config` SET `actions_json` =
'[{"label":"新增用户","action":"user-create","position":"toolbar","actionType":"create","buttonType":"primary","featureKey":"user-create"},{"label":"批量导入账号","action":"user-import","position":"toolbar","actionType":"custom","featureKey":"user-import"},{"label":"编辑","action":"user-edit","position":"toolbar","actionType":"edit","buttonType":"primary","featureKey":"user-edit"},{"label":"启用/停用","action":"user-toggle-status","position":"toolbar","actionType":"toggle-status","featureKey":"user-toggle-status"},{"label":"重置密码","action":"user-reset-password","position":"row","actionType":"custom","featureKey":"user-reset-password"},{"label":"分配角色","action":"user-assign-roles","position":"row","actionType":"custom","featureKey":"user-assign-roles"},{"label":"注销","action":"user-deregister","position":"row","actionType":"custom","buttonType":"danger","featureKey":"user-deregister"}]'
WHERE `resource_code` = 'system-users' AND `deleted` = 0 AND `actions_json` LIKE '%"permission"%';

UPDATE `sys_list_config` SET `actions_json` =
'[{"action":"role-create","label":"新增角色","position":"toolbar","buttonType":"primary","actionType":"create","featureKey":"role-create"},{"action":"role-edit","label":"编辑","position":"toolbar","buttonType":"primary","actionType":"edit","featureKey":"role-edit"},{"action":"role-assign-menus","label":"授权页面与功能","position":"row","actionType":"custom","featureKey":"role-assign-menus"},{"action":"role-apply-template","label":"套用岗位模板","position":"row","actionType":"custom","featureKey":"role-edit"},{"action":"role-data-scope","label":"配置数据范围","position":"row","actionType":"custom","featureKey":"role-assign-menus"},{"action":"role-toggle-status","label":"启用/停用","position":"toolbar","actionType":"toggle-status","featureKey":"role-toggle-status"}]'
WHERE `resource_code` = 'system-roles' AND `deleted` = 0 AND `actions_json` LIKE '%"permission"%';

UPDATE `sys_list_config` SET `actions_json` =
'[{"label":"新增参数","action":"config-create","position":"toolbar","actionType":"create","buttonType":"primary","featureKey":"config-create"},{"label":"编辑","action":"config-edit","position":"toolbar","actionType":"edit","buttonType":"primary","featureKey":"config-edit"},{"label":"批量删除","action":"system-config-batch-delete","position":"toolbar","skipWhen":{"op":"eq","field":"isSystem","value":true},"actionType":"batch-delete","buttonType":"danger","skippedLabel":"系统内置参数","featureKey":"config-delete"}]'
WHERE `resource_code` = 'system-configs' AND `deleted` = 0 AND `actions_json` LIKE '%"permission"%';

UPDATE `sys_list_config` SET `actions_json` =
'[{"label":"生成激活码","action":"invitation-create-activation","position":"toolbar","actionType":"custom","featureKey":"activation-create"},{"label":"创建邀请码","action":"invitation-create-invite","position":"toolbar","actionType":"custom","buttonType":"primary","featureKey":"invitation-create"},{"label":"停用","action":"invitation-disable","position":"toolbar","actionType":"custom","buttonType":"danger","featureKey":"invitation-disable"}]'
WHERE `resource_code` = 'system-invitations' AND `deleted` = 0 AND `actions_json` LIKE '%"permission"%';

UPDATE `sys_list_config` SET `actions_json` =
'[{"action":"file-cleanup","label":"清理孤儿文件","position":"toolbar","actionType":"request","submit":{"api":"/system/files/cleanup-orphans","method":"POST"},"confirmTitle":"清理孤儿文件","confirmMessage":"将删除所有未绑定业务、且超过保留时长的文件，删除后不可恢复。","successMessage":"本次清理 {result} 个文件","featureKey":"system_file"},{"action":"file-download","label":"下载","position":"row","actionType":"download","submit":{"api":"/system/files/{id}/content","method":"GET"},"featureKey":"system_file"},{"action":"file-delete","label":"删除","position":"toolbar","buttonType":"danger","actionType":"delete","submit":{"api":"/system/files/{id}","method":"DELETE"},"disabledWhen":{"field":"bizId","op":"notEmpty"},"skippedLabel":"已绑定业务数据","confirmTitle":"删除文件","featureKey":"system_file"}]'
WHERE `resource_code` = 'system-files' AND `deleted` = 0 AND `actions_json` LIKE '%"permission"%';

UPDATE `sys_list_config` SET `actions_json` =
'[{"action":"operlog-detail","label":"详情","position":"row","actionType":"form","formKey":"system-operlogs:detail","featureKey":"system_oper_log"}]'
WHERE `resource_code` = 'system-operlogs' AND `deleted` = 0 AND `actions_json` LIKE '%"permission"%';

UPDATE `sys_list_config` SET `actions_json` =
'[{"action":"miniapp-edit","label":"编辑","position":"toolbar","buttonType":"primary","actionType":"edit","featureKey":"user-edit"},{"action":"miniapp-toggle-status","label":"启用/停用","position":"toolbar","actionType":"toggle-status","featureKey":"user-toggle-status"},{"action":"miniapp-deregister","label":"注销","position":"row","buttonType":"danger","actionType":"custom","featureKey":"user-deregister"}]'
WHERE `resource_code` = 'system-users-miniapp' AND `deleted` = 0 AND `actions_json` LIKE '%"permission"%';

UPDATE `sys_list_config` SET `actions_json` =
'[{"action":"dict-type-create","label":"新增类型","position":"toolbar","buttonType":"primary","actionType":"create","formKey":"system-dict-types:dialog","featureKey":"dict-type-create"},{"action":"dict-type-edit","label":"编辑","position":"row","buttonType":"primary","actionType":"edit","formKey":"system-dict-types:dialog","featureKey":"dict-type-edit"},{"action":"dict-type-delete","label":"删除","position":"row","buttonType":"danger","actionType":"delete","confirmTitle":"删除确认","confirmMessage":"确定删除字典类型「{name}」吗？类型下存在条目时将无法删除。","featureKey":"dict-type-delete"}]'
WHERE `resource_code` = 'system-dict-types' AND `deleted` = 0 AND `actions_json` LIKE '%"permission"%';

UPDATE `sys_list_config` SET `actions_json` =
'[{"action":"dict-item-create","label":"新增条目","position":"toolbar","buttonType":"primary","actionType":"create","formKey":"system-dict-items:dialog","featureKey":"dict-item-create"},{"action":"dict-item-edit","label":"编辑","position":"row","buttonType":"primary","actionType":"edit","formKey":"system-dict-items:dialog","featureKey":"dict-item-edit"},{"action":"dict-item-delete","label":"删除","position":"row","buttonType":"danger","actionType":"delete","confirmTitle":"删除确认","confirmMessage":"确定删除字典条目「{name}」吗？删除后业务表单将不再出现该选项。","featureKey":"dict-item-delete"}]'
WHERE `resource_code` = 'system-dict-items' AND `deleted` = 0 AND `actions_json` LIKE '%"permission"%';

UPDATE `sys_list_config` SET `actions_json` =
'[{"action":"org-create-root","label":"新增顶级组织","position":"toolbar","buttonType":"primary","actionType":"create","formKey":"system-organizations:dialog","featureKey":"system_organization_manage"},{"action":"org-create-child","label":"新增下级","position":"toolbar","actionType":"create","formKey":"system-organizations:dialog","selectionMode":"single","seedFromSelection":{"parentId":"id","orgType":"orgType"},"featureKey":"system_organization_manage"},{"action":"org-edit","label":"编辑","position":"toolbar","actionType":"edit","formKey":"system-organizations:dialog","featureKey":"system_organization_manage"},{"action":"org-delete","label":"删除","position":"toolbar","buttonType":"danger","actionType":"delete","selectionMode":"single","confirmTitle":"删除组织","confirmMessage":"确定删除组织「{name}」吗？有下级组织、部门、用户或业务数据时会被拒绝。","featureKey":"system_organization_manage"}]'
WHERE `resource_code` = 'system-organizations' AND `deleted` = 0 AND `actions_json` LIKE '%"permission"%';

UPDATE `sys_list_config` SET `actions_json` =
'[{"action":"dept-create-root","label":"新增顶级部门","position":"toolbar","buttonType":"primary","actionType":"create","formKey":"system-departments:dialog","featureKey":"system_department_manage"},{"action":"dept-create-child","label":"新增下级","position":"toolbar","actionType":"create","formKey":"system-departments:dialog","selectionMode":"single","seedFromSelection":{"parentId":"id"},"featureKey":"system_department_manage"},{"action":"dept-edit","label":"编辑","position":"toolbar","actionType":"edit","formKey":"system-departments:dialog","featureKey":"system_department_manage"},{"action":"dept-delete","label":"删除","position":"toolbar","buttonType":"danger","actionType":"delete","selectionMode":"single","confirmTitle":"删除部门","confirmMessage":"确定删除部门「{name}」吗？存在下级部门或用户时会被拒绝。","featureKey":"system_department_manage"}]'
WHERE `resource_code` = 'system-departments' AND `deleted` = 0 AND `actions_json` LIKE '%"permission"%';

UPDATE `sys_list_config` SET `actions_json` =
'[{"action":"code-rule-edit","label":"编辑","position":"row","actionType":"edit","formKey":"system-code-rules:dialog","featureKey":"code-rule-edit"}]'
WHERE `resource_code` = 'system-code-rules' AND `deleted` = 0 AND `actions_json` LIKE '%"permission"%';

-- ----------------------------------------------------------------------------
-- 2) 表单提交按钮 submit_feature_keys 兜底回填：与运行期回填任务的产出一致
--    （同页全部相关功能键，任一命中即可提交）。存量库已被任务回填，语句不命中。
-- ----------------------------------------------------------------------------

UPDATE `sys_form_config` SET `submit_feature_keys` =
'dict-type-create,dict-type-edit,dict-type-delete,dict-item-create,dict-item-edit,dict-item-delete'
WHERE `form_key` = 'system-dict-types:dialog' AND `deleted` = 0
  AND (`submit_feature_keys` IS NULL OR `submit_feature_keys` = '');

UPDATE `sys_form_config` SET `submit_feature_keys` =
'dict-type-create,dict-type-edit,dict-type-delete,dict-item-create,dict-item-edit,dict-item-delete'
WHERE `form_key` = 'system-dict-items:dialog' AND `deleted` = 0
  AND (`submit_feature_keys` IS NULL OR `submit_feature_keys` = '');

UPDATE `sys_form_config` SET `submit_feature_keys` = 'system_organization_manage'
WHERE `form_key` = 'system-organizations:dialog' AND `deleted` = 0
  AND (`submit_feature_keys` IS NULL OR `submit_feature_keys` = '');

UPDATE `sys_form_config` SET `submit_feature_keys` = 'system_department_manage'
WHERE `form_key` = 'system-departments:dialog' AND `deleted` = 0
  AND (`submit_feature_keys` IS NULL OR `submit_feature_keys` = '');

UPDATE `sys_form_config` SET `submit_feature_keys` = 'code-rule-edit'
WHERE `form_key` = 'system-code-rules:dialog' AND `deleted` = 0
  AND (`submit_feature_keys` IS NULL OR `submit_feature_keys` = '');

-- ----------------------------------------------------------------------------
-- 3) 角色「高级码视图」表单下线：预设权限 CSV 已随本脚本删除，高级视图失去存在意义
-- ----------------------------------------------------------------------------

UPDATE `sys_form_config` SET `deleted` = 1
WHERE `form_key` = 'system-roles:advanced-codes' AND `deleted` = 0;

-- ----------------------------------------------------------------------------
-- 4) sys_feature 过渡列退役：先删索引再删列
-- ----------------------------------------------------------------------------

DROP INDEX `idx_sys_feature_legacy_code` ON `sys_feature`;

ALTER TABLE `sys_feature` DROP COLUMN `legacy_permission_code`;

-- ----------------------------------------------------------------------------
-- 5) 角色预设权限 CSV 退役：接口准入只认 sys_feature_api，CSV 无人读取
-- ----------------------------------------------------------------------------

ALTER TABLE `sys_role` DROP COLUMN `permission_codes`;

-- ----------------------------------------------------------------------------
-- 6) 菜单权限码数据清空：列保留（冻结编辑链防误加），功能键已全面接管
-- ----------------------------------------------------------------------------

UPDATE `sys_menu` SET `permission_code` = NULL WHERE `permission_code` IS NOT NULL;

-- ----------------------------------------------------------------------------
-- 半实施续跑提示：DDL 段（第 4/5 节）失败时按报错缺哪条补哪条手工执行，
-- 数据段全部幂等可重复执行。
-- ----------------------------------------------------------------------------
