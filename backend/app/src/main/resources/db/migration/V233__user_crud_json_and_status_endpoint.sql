-- ============================================================================
-- V233：用户管理 crud_json 下沉 + 后端新增启停端点
--       （底座镜像，须与 cornerstone-core 的 V200 一字不差）
--
-- 背景：用户管理页宿主（UserManagementView）手写了 createApi/updateApi 与
--       create/update payload 组装、启停走「PUT /{id} 全量更新并原样带回部门」。
--       配套后端已新增 PUT /api/system/users/{id}/status（只切状态、不重写资料，
--       停用踢会话），引擎 crud_json.api.status 可直接驱动启停，宿主不再手写
--       toggleStatusApi。本脚本给 system-users 种 crud_json，让新增/编辑/启停
--       三个常规通道全部由配置驱动；导入/重置密码/分配角色/注销仍走宿主
--       extraActions（动作配置未动）。
--
-- crud_json 语义（与原宿主 buildCreatePayload/buildUpdatePayload 逐字段等价）：
--   api.base    /system/users：create POST /system/users、update PUT /system/users/{id}
--               （endpoint /system/users/page 去 /page 推导同值，显式写出便于阅读）；
--   api.status  缺省即 PUT /{id}/status、active/disabled，零额外键；
--   payload.create  提交全部表单字段，username/displayName trim，可空字段空串转 null；
--   payload.update  不带 username/initialPassword（后端编辑接口本就不收），
--               显式带 departmentId 且 emptyToNull——空值即解绑部门（原来靠宿主
--               `trimToUndefined(form.departmentId) ?? null` 表达同一语义）；
--               institutionId/remark 同样 emptyToNull 保持原样。
--
-- 归属：sys_list_config 是底座表，本文件须与核心侧
--   cornerstone-core/src/main/resources/cornerstone/migration/V200__user_crud_json_and_status_endpoint.sql
--   的 SQL 内容一字不差。
--
-- 权限提示：新端点按方法级 @FeatureApi("user-toggle-status") 由 FeatureBootstrap
--   启动时幂等补绑 sys_feature_api，无需迁移播种；功能键本就属于用户管理页，
--   存量角色授权不变。
--
-- 生产兼容自查：纯 DML；UPDATE 按 resource_code + crud_json IS NULL 护栏命中，
--   管理员已配过 crud_json 时整条 no-op 不覆盖；无 DDL/CTE/窗口函数/IF()/PREPARE。
-- ============================================================================
UPDATE `sys_list_config`
SET `crud_json` = '{"api":{"mode":"rest","base":"/system/users","status":{}},"payload":{"create":{"fields":["institutionId","departmentId","username","displayName","phone","initialPassword","status","remark"],"trim":["username","displayName"],"emptyToNull":["institutionId","departmentId","phone","initialPassword","status","remark"]},"update":{"fields":["institutionId","departmentId","displayName","phone","status","remark"],"trim":["displayName"],"emptyToNull":["institutionId","departmentId","phone","status","remark"]}}}',
    `updated_at` = CURRENT_TIMESTAMP
WHERE `resource_code` = 'system-users'
  AND `deleted` = 0
  AND `crud_json` IS NULL;
