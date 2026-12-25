-- ============================================================================
-- V218：权限码体系退役收尾（DDL 与底座 V188 一字不差；列表/表单的教培与组织
--       模块数据段只在教培轨——底座产物禁带教培名词，见词表守护测试）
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
'[{"label":"新增学员","action":"student-create","position":"toolbar","actionType":"create","buttonType":"primary","featureKey":"student-create"},{"label":"导入学员","action":"student-import","position":"toolbar","actionType":"custom","featureKey":"student-create"},{"label":"编辑","action":"student-edit","position":"toolbar","actionType":"edit","buttonType":"primary","featureKey":"student-edit"},{"label":"联系人","action":"student-contact","position":"row","actionType":"custom"},{"label":"考勤","action":"student-attendance","position":"row","actionType":"custom"},{"label":"在班","action":"student-roster","position":"row","actionType":"custom"},{"label":"批量删除","action":"student-batch-delete","position":"toolbar","actionType":"batch-delete","buttonType":"danger","featureKey":"student-delete"}]'
WHERE `resource_code` = 'education-students' AND `deleted` = 0 AND `actions_json` LIKE '%"permission"%';

UPDATE `sys_list_config` SET `actions_json` =
'[{"label":"生成激活码","action":"invitation-create-activation","position":"toolbar","actionType":"custom","featureKey":"activation-create"},{"label":"创建邀请码","action":"invitation-create-invite","position":"toolbar","actionType":"custom","buttonType":"primary","featureKey":"invitation-create"},{"label":"停用","action":"invitation-disable","position":"toolbar","actionType":"custom","buttonType":"danger","featureKey":"invitation-disable"}]'
WHERE `resource_code` = 'system-invitations' AND `deleted` = 0 AND `actions_json` LIKE '%"permission"%';

UPDATE `sys_list_config` SET `actions_json` =
'[{"label":"新增教师","action":"teacher-create","position":"toolbar","actionType":"create","buttonType":"primary","featureKey":"teacher-create"},{"label":"导入档案","action":"teacher-import","position":"toolbar","actionType":"custom","featureKey":"teacher-import"},{"label":"导出","action":"teacher-export","position":"toolbar","actionType":"custom"},{"label":"匹配账号","action":"teacher-link","position":"toolbar","actionType":"custom","featureKey":"teacher-account-link"},{"label":"统计","action":"teacher-stats","position":"toolbar","actionType":"custom"},{"label":"编辑","action":"teacher-edit","position":"toolbar","actionType":"edit","buttonType":"primary","featureKey":"teacher-edit"},{"label":"批量删除","action":"teacher-batch-delete","position":"toolbar","actionType":"batch-delete","buttonType":"danger","featureKey":"teacher-delete"}]'
WHERE `resource_code` = 'education-teachers' AND `deleted` = 0 AND `actions_json` LIKE '%"permission"%';

UPDATE `sys_list_config` SET `actions_json` =
'[{"label":"新增课程","action":"course-create","position":"toolbar","actionType":"create","buttonType":"primary","featureKey":"course-create"},{"label":"编辑","action":"course-edit","position":"toolbar","actionType":"edit","buttonType":"primary","featureKey":"course-edit"},{"label":"批量删除","action":"course-batch-delete","position":"toolbar","actionType":"batch-delete","buttonType":"danger","featureKey":"course-delete"}]'
WHERE `resource_code` = 'education-courses' AND `deleted` = 0 AND `actions_json` LIKE '%"permission"%';

UPDATE `sys_list_config` SET `actions_json` =
'[{"action":"file-cleanup","label":"清理孤儿文件","position":"toolbar","actionType":"request","submit":{"api":"/system/files/cleanup-orphans","method":"POST"},"confirmTitle":"清理孤儿文件","confirmMessage":"将删除所有未绑定业务、且超过保留时长的文件，删除后不可恢复。","successMessage":"本次清理 {result} 个文件","featureKey":"system_file"},{"action":"file-download","label":"下载","position":"row","actionType":"download","submit":{"api":"/system/files/{id}/content","method":"GET"},"featureKey":"system_file"},{"action":"file-delete","label":"删除","position":"toolbar","buttonType":"danger","actionType":"delete","submit":{"api":"/system/files/{id}","method":"DELETE"},"disabledWhen":{"field":"bizId","op":"notEmpty"},"skippedLabel":"已绑定业务数据","confirmTitle":"删除文件","featureKey":"system_file"}]'
WHERE `resource_code` = 'system-files' AND `deleted` = 0 AND `actions_json` LIKE '%"permission"%';

UPDATE `sys_list_config` SET `actions_json` =
'[{"action":"operlog-detail","label":"详情","position":"row","actionType":"form","formKey":"system-operlogs:detail","featureKey":"system_oper_log"}]'
WHERE `resource_code` = 'system-operlogs' AND `deleted` = 0 AND `actions_json` LIKE '%"permission"%';

UPDATE `sys_list_config` SET `actions_json` =
'[{"label":"新建公告","action":"announcement-create","position":"toolbar","actionType":"custom","buttonType":"primary","featureKey":"announcement-create"},{"label":"模板维护","action":"announcement-templates","position":"toolbar","actionType":"custom"},{"label":"查看","action":"announcement-detail","position":"row","actionType":"custom","buttonType":"primary"},{"label":"编辑","action":"announcement-edit","position":"toolbar","actionType":"custom","buttonType":"primary","featureKey":"announcement-edit"},{"label":"发布","action":"announcement-publish","position":"row","actionType":"custom","buttonType":"primary","featureKey":"announcement-publish"},{"label":"删除","action":"announcement-delete","position":"toolbar","actionType":"custom","buttonType":"danger","featureKey":"announcement-delete"},{"label":"撤回","action":"announcement-recall","position":"row","actionType":"custom","buttonType":"danger","featureKey":"announcement-recall"}]'
WHERE `resource_code` = 'education-announcements' AND `deleted` = 0 AND `actions_json` LIKE '%"permission"%';

UPDATE `sys_list_config` SET `actions_json` =
'[{"label":"新增班型","action":"class-type-create","position":"toolbar","actionType":"create","buttonType":"primary","featureKey":"class-type-create"},{"label":"编辑","action":"class-type-edit","position":"toolbar","actionType":"edit","buttonType":"primary","featureKey":"class-type-edit"},{"label":"批量删除","action":"class-type-batch-delete","position":"toolbar","actionType":"batch-delete","buttonType":"danger","featureKey":"class-type-delete"}]'
WHERE `resource_code` = 'education-class-types' AND `deleted` = 0 AND `actions_json` LIKE '%"permission"%';

UPDATE `sys_list_config` SET `actions_json` =
'[{"label":"新增教室","action":"classroom-create","position":"toolbar","actionType":"create","buttonType":"primary","featureKey":"classroom-create"},{"label":"编辑","action":"classroom-edit","position":"toolbar","actionType":"edit","buttonType":"primary","featureKey":"classroom-edit"},{"label":"批量删除","action":"classroom-batch-delete","position":"toolbar","actionType":"batch-delete","buttonType":"danger","featureKey":"classroom-delete"}]'
WHERE `resource_code` = 'organization-classrooms' AND `deleted` = 0 AND `actions_json` LIKE '%"permission"%';

UPDATE `sys_list_config` SET `actions_json` =
'[{"label":"新增收费项目","action":"fee-item-create","position":"toolbar","actionType":"create","buttonType":"primary","featureKey":"fee-item-create"},{"label":"编辑","action":"fee-item-edit","position":"toolbar","actionType":"edit","buttonType":"primary","featureKey":"fee-item-edit"},{"label":"价目","action":"fee-item-price","position":"row","actionType":"custom","buttonType":"primary","featureKey":"fee-price-edit"},{"label":"批量删除","action":"fee-item-batch-delete","position":"toolbar","actionType":"batch-delete","buttonType":"danger","featureKey":"fee-item-delete"}]'
WHERE `resource_code` = 'education-fee-items' AND `deleted` = 0 AND `actions_json` LIKE '%"permission"%';

UPDATE `sys_list_config` SET `actions_json` =
'[{"label":"新增校区","action":"campus-create","position":"toolbar","actionType":"create","buttonType":"primary","featureKey":"campus-create"},{"label":"编辑","action":"campus-edit","position":"toolbar","actionType":"edit","buttonType":"primary","featureKey":"campus-edit"},{"label":"批量删除","action":"campus-batch-delete","position":"toolbar","actionType":"batch-delete","buttonType":"danger","featureKey":"campus-delete"}]'
WHERE `resource_code` = 'organization-campuses' AND `deleted` = 0 AND `actions_json` LIKE '%"permission"%';

UPDATE `sys_list_config` SET `actions_json` =
'[{"label":"新增学期","action":"term-create","position":"toolbar","actionType":"create","buttonType":"primary","featureKey":"term-create"},{"label":"编辑","action":"term-edit","position":"toolbar","actionType":"edit","buttonType":"primary","featureKey":"term-edit"},{"label":"批量删除","action":"term-batch-delete","position":"toolbar","actionType":"batch-delete","buttonType":"danger","featureKey":"term-delete"}]'
WHERE `resource_code` = 'organization-terms' AND `deleted` = 0 AND `actions_json` LIKE '%"permission"%';

UPDATE `sys_list_config` SET `actions_json` =
'[{"action":"class-create","label":"新增班级","position":"toolbar","buttonType":"primary","actionType":"create","featureKey":"class-create"},{"action":"class-import","label":"导入班级","position":"toolbar","actionType":"custom","featureKey":"class-create"},{"action":"class-profile","label":"档案","position":"toolbar","selectionMode":"single","actionType":"custom"},{"action":"class-edit","label":"编辑","position":"toolbar","selectionMode":"single","buttonType":"primary","actionType":"edit","featureKey":"class-edit"},{"action":"class-delete","label":"删除","position":"toolbar","selectionMode":"single","buttonType":"danger","actionType":"delete","featureKey":"class-delete"}]'
WHERE `resource_code` = 'education-classes' AND `deleted` = 0 AND `actions_json` LIKE '%"permission"%';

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

UPDATE `sys_list_config` SET `actions_json` =
'[{"action":"roster-create","label":"新增入班","position":"toolbar","buttonType":"primary","actionType":"create","featureKey":"roster-create"},{"action":"roster-import","label":"批量分班","position":"toolbar","actionType":"custom","featureKey":"roster-create"},{"action":"roster-help","label":"帮助","position":"toolbar","actionType":"custom"},{"action":"roster-parent","label":"联系人","position":"toolbar","selectionMode":"single","actionType":"custom"},{"action":"roster-remove","label":"移除","position":"toolbar","selectionMode":"single","buttonType":"danger","actionType":"delete","featureKey":"roster-remove"}]'
WHERE `resource_code` = 'education-class-roster' AND `deleted` = 0 AND `actions_json` LIKE '%"permission"%';

UPDATE `sys_list_config` SET `actions_json` =
'[{"action":"schedule-create","label":"新增排课","position":"toolbar","buttonType":"primary","actionType":"custom","featureKey":"schedule-lesson-create"},{"action":"schedule-plan-list","label":"周期计划","position":"toolbar","actionType":"custom"},{"action":"schedule-rule-list","label":"排课规则","position":"toolbar","actionType":"custom"},{"action":"schedule-help","label":"帮助","position":"toolbar","actionType":"custom"},{"action":"schedule-edit","label":"编辑","position":"row","buttonType":"primary","actionType":"custom","featureKey":"schedule-lesson-edit"},{"action":"schedule-delete","label":"删除","position":"row","buttonType":"danger","actionType":"delete","featureKey":"schedule-lesson-delete"},{"action":"schedule-related-jump","label":"查看原停课","position":"row","actionType":"custom"}]'
WHERE `resource_code` = 'education-schedule-lessons' AND `deleted` = 0 AND `actions_json` LIKE '%"permission"%';

UPDATE `sys_list_config` SET `actions_json` =
'[{"action":"fee-ledger-generate","label":"生成台账","position":"toolbar","buttonType":"primary","actionType":"custom","featureKey":"fee-ledger-generate"},{"action":"fee-ledger-create","label":"新增台账","position":"toolbar","buttonType":"primary","actionType":"custom","featureKey":"fee-ledger-create"},{"action":"fee-ledger-edit","label":"编辑","position":"toolbar","selectionMode":"single","buttonType":"primary","actionType":"custom","featureKey":"fee-ledger-edit"},{"action":"fee-ledger-delete","label":"删除","position":"toolbar","selectionMode":"single","buttonType":"danger","actionType":"delete","featureKey":"fee-ledger-delete"},{"action":"fee-ledger-export-sheet","label":"导出合表","position":"toolbar","actionType":"custom"},{"action":"fee-ledger-export-detail","label":"导出明细","position":"toolbar","actionType":"custom"},{"action":"fee-ledger-payment","label":"收款","position":"row","buttonType":"primary","actionType":"custom","featureKey":"fee-payment-create"},{"action":"fee-ledger-monthly","label":"逐月/出勤","position":"row","buttonType":"primary","actionType":"custom","featureKey":"fee-monthly-override"}]'
WHERE `resource_code` = 'education-fee-ledgers' AND `deleted` = 0 AND `actions_json` LIKE '%"permission"%';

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

UPDATE `sys_form_config` SET `submit_feature_keys` =
'class-create,class-edit,class-delete,class-teacher-create,class-teacher-edit,class-teacher-delete,class-primary-teacher-set'
WHERE `form_key` = 'education-classes:dialog' AND `deleted` = 0
  AND (`submit_feature_keys` IS NULL OR `submit_feature_keys` = '');

UPDATE `sys_form_config` SET `submit_feature_keys` = 'roster-create,roster-remove'
WHERE `form_key` = 'education-class-roster:dialog' AND `deleted` = 0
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
