-- ============================================================================
-- V170: 角色管理「高级视图」改为配置化表单
-- 背景：历史预设权限码（sys_role.permission_codes CSV）此前由 RoleManagementView
--   手写 el-drawer 维护。表单引擎新增 code-list 控件后，这段界面可以完全由
--   sys_form_config(mode=action) + 列表按钮 actionType=form 驱动，宿主代码只留
--   「授权页面与按钮」弹窗。
-- 双胞胎脚本：backend/cornerstone-core/src/main/resources/cornerstone/migration/
--   V159__role_advanced_codes_form.sql，两份内容一字不差。
-- 生产兼容自查：纯 DML；JSON_SEARCH/JSON_SET/SUBSTRING_INDEX/CONCAT 均为 MySQL 8.0
--   标准函数，无 CTE/窗口函数/IF()；插入前判 form_key 是否存在，按钮更新只改
--   role-advanced-csv 这一项，其余动作原样保留，重复执行不产生重复行。
-- 半实施失败处理：若表单已插入、按钮未更新，只需重跑第 2 段（SET + UPDATE）；
--   若按钮已更新、表单未插入，重跑第 1 段即可。
-- ============================================================================

-- 1) 新增「高级视图」抽屉表单（mode=action，字段由 code-list 承接）
SET @role_advanced_form_exists = (
    SELECT COUNT(*) FROM `sys_form_config`
    WHERE `form_key` = 'system-roles:advanced-codes' AND `deleted` = 0
);

INSERT INTO `sys_form_config`
    (`id`, `form_key`, `form_name`, `group_name`, `resource_code`, `mode`, `container`,
     `config_json`, `submit_permission`, `status`, `sort_no`, `remark`)
SELECT 101020, 'system-roles:advanced-codes', '角色高级视图：历史预设权限码', '系统设置',
       'system-roles', 'action', 'drawer',
       '{
  "title": "高级视图：历史预设权限码",
  "width": "560px",
  "labelWidth": "88px",
  "labelPosition": "right",
  "gridColumns": 2,
  "description": "这里直接维护角色的历史预设权限码，仅供平台管理员清理遗留授权。新增授权请在「授权页面与按钮」中勾选；在此删除的码会立即从该角色所有用户身上撤下，保存后相关用户需重新登录。",
  "submitText": "保存权限码",
  "dataSource": { "type": "row" },
  "fields": [
    { "field": "roleName", "label": "角色", "type": "input", "disabledOn": ["action"], "gridSpan": 1 },
    { "field": "roleCode", "label": "角色编码", "type": "input", "disabledOn": ["action"], "gridSpan": 1 },
    { "field": "permissionCodes", "label": "历史预设权限码", "type": "code-list", "rows": 12, "gridSpan": 2, "placeholder": "多个权限码用逗号或换行分隔，如 system:user:manage, education:fee:write" }
  ],
  "submit": {
    "action": {
      "api": "/system/roles/{id}",
      "method": "PUT",
      "path": { "id": "row.id" },
      "payload": {
        "roleName": "row.roleName",
        "permissionCodes": "form.permissionCodes",
        "status": "row.status",
        "remark": "row.remark"
      }
    },
    "successMessage": "权限码已保存，相关用户需重新登录后生效",
    "closeOnSuccess": true,
    "reload": "auto"
  }
}',
       'system:role:manage', 'active', 20,
       '角色管理「高级视图」抽屉；code-list 字段按逗号/换行拆分权限码'
FROM DUAL
WHERE @role_advanced_form_exists = 0;

-- 2) 列表按钮从宿主 custom 动作切到内置 form 动作
SET @role_advanced_idx = (
    SELECT SUBSTRING_INDEX(
               SUBSTRING_INDEX(
                   JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'role-advanced-csv', NULL, '$[*].action')),
                   '[', -1),
               ']', 1)
    FROM `sys_list_config`
    WHERE `resource_code` = 'system-roles' AND `deleted` = 0
    LIMIT 1
);

UPDATE `sys_list_config`
SET `actions_json` = JSON_UNQUOTE(
        JSON_SET(
            `actions_json`,
            CONCAT('$[', @role_advanced_idx, '].actionType'), 'form',
            CONCAT('$[', @role_advanced_idx, '].formKey'), 'system-roles:advanced-codes'
        )
    )
WHERE `resource_code` = 'system-roles' AND `deleted` = 0
  AND @role_advanced_idx IS NOT NULL;
