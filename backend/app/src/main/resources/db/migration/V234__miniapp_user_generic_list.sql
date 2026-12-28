-- ============================================================================
-- V234：小程序账号切通用列表——后端权威收窄注册来源 + 宿主瘦身
--       （教培侧镜像，须与 cornerstone-core 的 V201 一字不差）
--
-- 背景：小程序账号页（system-users-miniapp，配置 1018）与后台账号共用一张
--       sys_user_account，原 endpoint 走旧业务接口 /system/users/page，注册来源
--       收窄靠前端 fixedParams 传 registerSource=WECHAT_MINIAPP 的约定；编辑启停
--       靠宿主 MiniappUserManagementView 手写 payload（从原行带回机构/部门）与
--       全量更新的启停。本脚本把该页切到通用单表查询 + 配置化 CRUD：
--
--   1) endpoint 切 /system/lists/system-users-miniapp/page；
--   2) query_table 指向已注册实体 sys_user_account（UserAccountMapper）；
--   3) query_meta_json：preGuard=MINIAPP_USER_SCOPE_GUARD——底座新增的前置校验
--      hook 无条件追加 register_source='WECHAT_MINIAPP' 并叠加机构/部门数据范围
--      （与旧接口 applyDataScope 同口径，后端权威收窄，伪造参数翻不出后台账号）；
--      fixedFilters 再放一条 PARAM_EQ(status)，让页头状态筛选继续生效
--      （平铺参数只有 institutionId/status 进固定过滤，不配即静默失效）；
--   4) crud_json：api.rest base=/system/users + api.status 空对象（缺省
--      PUT /{id}/status，与后台账号同款启停端点，只切状态、停用踢会话）；
--      payload.update 的 fields 白名单显式带 institutionId/departmentId——
--      这两个键不在弹窗表单里，由引擎提交链路「宿主 buildUpdatePayload 优先于
--      crud_json」的规则由宿主从原行带回（FormFieldType 没有 hidden 类型，
--      配置层表达不了「服务端管理字段」，见前端路线 A 的微宿主）。
--
-- 不在本脚本：菜单/功能/授权零改动。通用列表资源的接口绑定由
--   GenericListBindingBootstrap 按 menu_code=system_users_miniapp 幂等补绑
--   （/page 与 /list 两条资源绑定）；miniapp-edit / miniapp-toggle-status /
--   miniapp-deregister 三条功能与其接口绑定不变（编辑/启停在旧引导器绑的
--   #update 仍覆盖 PUT /system/users/{id}，启停改走 /status 端点后由
--   FeatureBootstrap 按方法级 @FeatureApi 幂等补绑，无需迁移）。
--
-- 归属：sys_list_config 是底座表，本文件须与核心侧
--   cornerstone-core/src/main/resources/cornerstone/migration/V201__miniapp_user_generic_list.sql
--   的 SQL 内容一字不差。
--
-- 生产兼容自查：纯 DML + MySQL 8 JSON 函数；endpoint/query_table/query_meta_json
--   三个标量列按 resource_code + 旧值护栏 UPDATE（可整脚本重放）；crud_json 用
--   IS NULL 护栏，管理员已配过则不覆盖；无 DDL/CTE/窗口函数/IF()/PREPARE。
--   写后回读：脚本不校验，灰度时手工核对 1018 三列与 crud_json。
-- ============================================================================
UPDATE `sys_list_config`
SET `endpoint` = '/system/lists/system-users-miniapp/page',
    `query_table` = 'sys_user_account',
    `query_meta_json` = '{"preGuard":"MINIAPP_USER_SCOPE_GUARD","fixedFilters":[{"type":"PARAM_EQ","field":"status","param":"status","valueType":"STRING"}]}',
    `updated_at` = CURRENT_TIMESTAMP
WHERE `resource_code` = 'system-users-miniapp'
  AND `deleted` = 0
  AND `endpoint` = '/system/users/page';

UPDATE `sys_list_config`
SET `crud_json` = '{"api":{"mode":"rest","base":"/system/users","status":{}},"payload":{"update":{"fields":["institutionId","departmentId","displayName","phone","status","remark"],"trim":["displayName"],"emptyToNull":["institutionId","departmentId","phone","status","remark"]}}}',
    `updated_at` = CURRENT_TIMESTAMP
WHERE `resource_code` = 'system-users-miniapp'
  AND `deleted` = 0
  AND `crud_json` IS NULL;
