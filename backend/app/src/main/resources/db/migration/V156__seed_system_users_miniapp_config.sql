-- ============================================================================
-- V156：用户管理补「注册来源」列，并新增「小程序账号」列表配置
--       （教培侧镜像，须与 cornerstone-core 的 V145 一字不差）
--
-- 背景：用户管理页改成单页双页签——「后台账号」沿用左树 + 原有配置，「小程序账号」
--       是同一张 sys_user_account 按 register_source 收窄的维护视图。后者没有新增、
--       导入、重置密码、分配角色：小程序账号由微信端自助注册，本来就没有后台口令，
--       这几个动作对它没有意义（重置密码反而会凭空给它发一个口令）。
--
-- 本脚本做两件事：
--   1) 给 system-users 的 columns_json 末尾追加「注册来源」列，让后台账号页也能一眼
--      看出某行是后台创建、邀请码注册还是小程序自助注册；
--   2) 种一行 system-users-miniapp 配置，endpoint 复用 /system/users/page，
--      页面侧固定下发 registerSource=WECHAT_MINIAPP。
--
-- 用 JSON_ARRAY_APPEND 往数组尾追加，不能写死下标：V140/V151 已经在「机构」后面插入过
-- 「部门」，下标随现场配置漂移。JSON_SEARCH 守卫保证整脚本重放不会重复追加。
--
-- 归属：sys_list_config 是底座表，本文件须与核心侧 cornerstone/migration/V145 一字不差。
-- 生产兼容自查：纯 DML + MySQL 8 JSON 函数，无 DDL、无 CTE/窗口函数/IF()/PREPARE；
--              INSERT IGNORE + 显式 id 1018，唯一键是 (resource_code, deleted)，重放结果一致。
-- menu_code 写 system_users：与「后台账号」同挂用户管理菜单，列表配置页才不会把它
--              归到「未关联」。该列由 core V130 / app V141 的 ALTER 补上，先于本脚本执行。
-- ============================================================================

UPDATE `sys_list_config`
SET `columns_json` = JSON_ARRAY_APPEND(
        `columns_json`, '$',
        JSON_OBJECT('prop', 'registerSource', 'label', '注册来源', 'width', 120,
                    'type', 'map',
                    'valueMap', JSON_OBJECT('ADMIN', '后台创建',
                                            'WECHAT_MINIAPP', '小程序',
                                            'INVITATION_CODE', '邀请码')))
WHERE `resource_code` = 'system-users' AND `deleted` = 0
  AND JSON_SEARCH(`columns_json`, 'one', 'registerSource', NULL, '$[*].prop') IS NULL;

INSERT IGNORE INTO `sys_list_config`
    (`id`, `resource_code`, `resource_name`, `menu_code`, `endpoint`, `page_size`,
     `columns_json`, `query_json`, `actions_json`, `form_json`, `page_json`, `dialog_json`,
     `status`, `remark`, `deleted`)
VALUES
(1018, 'system-users-miniapp', '小程序账号', 'system_users', '/system/users/page', 20,
 '[
   {"prop":"username","label":"账号","width":160},
   {"prop":"displayName","label":"显示名称","minWidth":140},
   {"prop":"phone","label":"手机号","width":140},
   {"prop":"status","label":"状态","width":120,"type":"dict","dictType":"common_status","tagTypeMap":{"active":"success","disabled":"info"}},
   {"prop":"lastLoginAt","label":"最近登录","width":180,"type":"datetime"},
   {"prop":"remark","label":"备注","minWidth":180}
 ]',
 '[
   {"field":"keyword","label":"关键字","type":"input","placeholder":"账号/显示名称/手机号"},
   {"field":"status","label":"状态","type":"dict-select","dictType":"common_status"}
 ]',
 '[
   {"action":"miniapp-edit","label":"编辑","position":"toolbar","buttonType":"primary","permission":"system:user:manage","actionType":"edit"},
   {"action":"miniapp-toggle-status","label":"启用/停用","position":"toolbar","permission":"system:user:manage","actionType":"toggle-status"},
   {"action":"miniapp-deregister","label":"注销","position":"row","buttonType":"danger","permission":"system:user:manage","actionType":"custom"}
 ]',
 '{
   "labelWidth": "auto",
   "labelPosition": "top",
   "gridColumns": 1,
   "fields": [
     { "field": "displayName", "label": "显示名称", "type": "input", "required": true, "maxlength": 64 },
     { "field": "phone", "label": "手机号", "type": "input", "maxlength": 32 },
     { "field": "status", "label": "状态", "type": "select", "optionsLoader": "status", "defaultValue": "active" },
     { "field": "remark", "label": "备注", "type": "textarea", "rows": 3, "maxlength": 500 }
   ]
 }',
 '{"description":"这里列出从微信小程序自助注册的账号。这类账号由小程序侧注册，没有后台登录口令，只能改资料、启停用或注销；注销后需在小程序重新注册。","emptyText":"当前筛选范围下暂无小程序账号。","selectable":true}',
 '{
   "width": "640px",
   "createTitle": "新增小程序账号",
   "editTitle": "编辑小程序账号",
   "submitText": "保存",
   "cancelText": "取消",
   "createMessage": "账号已创建",
   "updateMessage": "账号已更新",
   "reloadAfterSubmit": true
 }',
 'active', '系统设置-小程序账号列表（按注册来源收窄）', 0);
