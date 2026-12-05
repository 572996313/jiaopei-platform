-- ============================================================================
-- V146：常用操作上移工具栏（编辑 / 删除 / 启停）
--
-- 背景：客户反馈行内操作按钮太占空间。编辑、删除、启停改为优先放表格上方工具栏，
--       只作用于勾选行；行内空间留给与当前行强相关的业务动作。
--
-- 前端语义（与本次引擎改动配套）：
--   - 编辑 toolbar：必须恰好勾选 1 行，未选/多选置灰并提示；
--   - 启停 toolbar：渲染成「启用/停用」下拉，作用于勾选行，已是目标状态的行跳过；
--   - 删除 toolbar：走批量通道，一次确认后逐条调用 deleteApi（有 batchDeleteApi 则一次请求）。
-- 因此本脚本把动作的 position 从 row 改成 toolbar，并给页面壳打开 selectable。
-- 已有 batch-delete 动作（V145 追加）保持不变；本次只上移常规编辑/删除动作。
--
-- 兼容自查：纯 DML；只用 JSON_SEARCH / JSON_UNQUOTE / JSON_SET / JSON_REMOVE /
--          REPLACE / COALESCE / NULLIF，均为 MySQL 8.0 可用函数，无 DDL、
--          无 CTE/窗口函数/IF()/PREPARE。
--          每条语句都先 JSON_SEARCH 判空：管理员改过动作名/删过动作时自动 no-op，
--          重复执行结果一致；只改命中的键，不覆盖管理员调整过的其它配置。
-- ============================================================================

-- ---------------------------------------------------------------------------
-- 1) 编辑 / 启停：row → toolbar
-- ---------------------------------------------------------------------------

-- 用户：编辑、启停
UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'user-edit', NULL, '$[*].action')),
              '.action', '.position'), 'toolbar')
WHERE `resource_code` = 'system-users' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'user-edit', NULL, '$[*].action') IS NOT NULL;

UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'user-toggle-status', NULL, '$[*].action')),
              '.action', '.position'), 'toolbar')
WHERE `resource_code` = 'system-users' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'user-toggle-status', NULL, '$[*].action') IS NOT NULL;

-- 工具栏是「启用/停用」下拉，触发钮文案不再只写「停用」
UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'user-toggle-status', NULL, '$[*].action')),
              '.action', '.label'), '启用/停用')
WHERE `resource_code` = 'system-users' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'user-toggle-status', NULL, '$[*].action') IS NOT NULL;

-- 角色：编辑、启停
UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'role-edit', NULL, '$[*].action')),
              '.action', '.position'), 'toolbar')
WHERE `resource_code` = 'system-roles' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'role-edit', NULL, '$[*].action') IS NOT NULL;

UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'role-toggle-status', NULL, '$[*].action')),
              '.action', '.position'), 'toolbar')
WHERE `resource_code` = 'system-roles' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'role-toggle-status', NULL, '$[*].action') IS NOT NULL;

UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'role-toggle-status', NULL, '$[*].action')),
              '.action', '.label'), '启用/停用')
WHERE `resource_code` = 'system-roles' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'role-toggle-status', NULL, '$[*].action') IS NOT NULL;

-- 系统参数：编辑
UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'config-edit', NULL, '$[*].action')),
              '.action', '.position'), 'toolbar')
WHERE `resource_code` = 'system-configs' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'config-edit', NULL, '$[*].action') IS NOT NULL;

-- 学员 / 教师 / 课程 / 班型 / 收费项 / 教室 / 校区 / 学期：编辑
UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'student-edit', NULL, '$[*].action')),
              '.action', '.position'), 'toolbar')
WHERE `resource_code` = 'education-students' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'student-edit', NULL, '$[*].action') IS NOT NULL;

UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'teacher-edit', NULL, '$[*].action')),
              '.action', '.position'), 'toolbar')
WHERE `resource_code` = 'education-teachers' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'teacher-edit', NULL, '$[*].action') IS NOT NULL;

UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'course-edit', NULL, '$[*].action')),
              '.action', '.position'), 'toolbar')
WHERE `resource_code` = 'education-courses' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'course-edit', NULL, '$[*].action') IS NOT NULL;

UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'class-type-edit', NULL, '$[*].action')),
              '.action', '.position'), 'toolbar')
WHERE `resource_code` = 'education-class-types' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'class-type-edit', NULL, '$[*].action') IS NOT NULL;

UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'fee-item-edit', NULL, '$[*].action')),
              '.action', '.position'), 'toolbar')
WHERE `resource_code` = 'education-fee-items' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'fee-item-edit', NULL, '$[*].action') IS NOT NULL;

UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'classroom-edit', NULL, '$[*].action')),
              '.action', '.position'), 'toolbar')
WHERE `resource_code` = 'organization-classrooms' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'classroom-edit', NULL, '$[*].action') IS NOT NULL;

UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'campus-edit', NULL, '$[*].action')),
              '.action', '.position'), 'toolbar')
WHERE `resource_code` = 'organization-campuses' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'campus-edit', NULL, '$[*].action') IS NOT NULL;

UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'term-edit', NULL, '$[*].action')),
              '.action', '.position'), 'toolbar')
WHERE `resource_code` = 'organization-terms' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'term-edit', NULL, '$[*].action') IS NOT NULL;

-- 节次：编辑、删除一起上移（删除仍按 delete 动作走批量确认）
UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'time-slot-edit', NULL, '$[*].action')),
              '.action', '.position'), 'toolbar')
WHERE `resource_code` = 'organization-time-slots' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'time-slot-edit', NULL, '$[*].action') IS NOT NULL;

UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'time-slot-delete', NULL, '$[*].action')),
              '.action', '.position'), 'toolbar')
WHERE `resource_code` = 'organization-time-slots' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'time-slot-delete', NULL, '$[*].action') IS NOT NULL;

-- 文件：删除上移（已绑定业务的数据由前端 rowSelectable 挡在勾选之外）
UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'file-delete', NULL, '$[*].action')),
              '.action', '.position'), 'toolbar')
WHERE `resource_code` = 'system-files' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'file-delete', NULL, '$[*].action') IS NOT NULL;

-- 注册凭证：停用上移（仅启用中的凭证可勾选）
UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'invitation-disable', NULL, '$[*].action')),
              '.action', '.position'), 'toolbar')
WHERE `resource_code` = 'system-invitations' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'invitation-disable', NULL, '$[*].action') IS NOT NULL;

-- 公告：编辑、删除上移（仅草稿行可勾选）
UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'announcement-edit', NULL, '$[*].action')),
              '.action', '.position'), 'toolbar')
WHERE `resource_code` = 'education-announcements' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'announcement-edit', NULL, '$[*].action') IS NOT NULL;

UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'announcement-delete', NULL, '$[*].action')),
              '.action', '.position'), 'toolbar')
WHERE `resource_code` = 'education-announcements' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'announcement-delete', NULL, '$[*].action') IS NOT NULL;

-- ---------------------------------------------------------------------------
-- 2) 已有批量删除的资源：去掉行内单删动作
--
-- 这些资源的批量删除由 V145 追加的 batch-delete 动作承担；行内单删既占空间，
-- 又会让勾选守卫从「单删 disabled」推导，与批量预过滤口径重复。
-- 删除动作通过 JSON_SEARCH 按动作名定位；管理员已删过则 no-op。
-- ---------------------------------------------------------------------------

UPDATE `sys_list_config`
SET `actions_json` = JSON_REMOVE(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'config-delete', NULL, '$[*].action')),
              '.action', ''))
WHERE `resource_code` = 'system-configs' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'config-delete', NULL, '$[*].action') IS NOT NULL;

UPDATE `sys_list_config`
SET `actions_json` = JSON_REMOVE(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'student-delete', NULL, '$[*].action')),
              '.action', ''))
WHERE `resource_code` = 'education-students' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'student-delete', NULL, '$[*].action') IS NOT NULL;

UPDATE `sys_list_config`
SET `actions_json` = JSON_REMOVE(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'teacher-delete', NULL, '$[*].action')),
              '.action', ''))
WHERE `resource_code` = 'education-teachers' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'teacher-delete', NULL, '$[*].action') IS NOT NULL;

UPDATE `sys_list_config`
SET `actions_json` = JSON_REMOVE(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'course-delete', NULL, '$[*].action')),
              '.action', ''))
WHERE `resource_code` = 'education-courses' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'course-delete', NULL, '$[*].action') IS NOT NULL;

UPDATE `sys_list_config`
SET `actions_json` = JSON_REMOVE(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'class-type-delete', NULL, '$[*].action')),
              '.action', ''))
WHERE `resource_code` = 'education-class-types' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'class-type-delete', NULL, '$[*].action') IS NOT NULL;

UPDATE `sys_list_config`
SET `actions_json` = JSON_REMOVE(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'fee-item-delete', NULL, '$[*].action')),
              '.action', ''))
WHERE `resource_code` = 'education-fee-items' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'fee-item-delete', NULL, '$[*].action') IS NOT NULL;

UPDATE `sys_list_config`
SET `actions_json` = JSON_REMOVE(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'classroom-delete', NULL, '$[*].action')),
              '.action', ''))
WHERE `resource_code` = 'organization-classrooms' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'classroom-delete', NULL, '$[*].action') IS NOT NULL;

UPDATE `sys_list_config`
SET `actions_json` = JSON_REMOVE(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'campus-delete', NULL, '$[*].action')),
              '.action', ''))
WHERE `resource_code` = 'organization-campuses' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'campus-delete', NULL, '$[*].action') IS NOT NULL;

UPDATE `sys_list_config`
SET `actions_json` = JSON_REMOVE(`actions_json`,
      REPLACE(JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'term-delete', NULL, '$[*].action')),
              '.action', ''))
WHERE `resource_code` = 'organization-terms' AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'term-delete', NULL, '$[*].action') IS NOT NULL;

-- ---------------------------------------------------------------------------
-- 3) 打开多选：工具栏编辑/删除/启停都依赖勾选
-- ---------------------------------------------------------------------------

UPDATE `sys_list_config`
SET `page_json` = JSON_SET(COALESCE(NULLIF(`page_json`, ''), JSON_OBJECT()), '$.selectable', true)
WHERE `resource_code` IN (
        'system-users', 'system-roles', 'system-configs',
        'education-students', 'education-teachers', 'education-courses',
        'education-class-types', 'education-fee-items',
        'organization-classrooms', 'organization-campuses', 'organization-terms',
        'organization-time-slots',
        'system-files', 'system-invitations', 'education-announcements'
      )
  AND `deleted` = 0;
