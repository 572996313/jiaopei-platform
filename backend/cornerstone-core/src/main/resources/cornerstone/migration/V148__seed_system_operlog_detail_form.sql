-- ============================================================================
-- V159：操作日志详情改为通用表单配置（教培侧镜像，须与 cornerstone-core 的 V148 一字不差）
--
-- 背景：详情抽屉原先由 OperLogView.vue 手写 el-descriptions。本次把详情当作一张
--       mode=view 的通用表单存进 sys_form_config，列表动作 actionType=form +
--       formKey 指向它，页面代码不再维护抽屉内容。
--
-- 口径：
--   1) 表单 form_key 取 system-operlogs:detail，种子 id 取 2001；
--   2) 列表配置 id=1009 的 actions_json 整段覆盖为最终内容——比 JSON_SET 增量补丁
--      更简单，且整脚本重放幂等；
--   3) 详情只读：dataSource.type=row，直接消费列表行数据，不再请求接口。
--
-- 生产兼容自查：纯 DML，无 DDL、无 CTE/窗口函数/JSON_TABLE/IF()/PREPARE；
--              INSERT IGNORE + 显式 id，UPDATE 按 id + resource_code 定位。
-- ============================================================================

INSERT IGNORE INTO `sys_form_config`
    (`id`, `form_key`, `form_name`, `group_name`, `resource_code`, `mode`, `container`,
     `config_json`, `submit_permission`, `status`, `sort_no`, `version`, `remark`, `deleted`)
VALUES
(2001, 'system-operlogs:detail', '操作日志详情', '系统', 'system-operlogs', 'view', 'drawer',
 '{
   "title": "操作日志详情",
   "width": "560px",
   "labelWidth": "96px",
   "labelPosition": "right",
   "dataSource": {"type": "row"},
   "fields": [
     {"field": "createdAt", "label": "操作时间", "type": "datetime", "gridSpan": 2},
     {"field": "operation", "label": "操作名称", "type": "text", "gridSpan": 2},
     {"field": "actionType", "label": "操作类型", "type": "renderer", "renderer": "operLogActionType", "gridSpan": 1},
     {"field": "success", "label": "状态", "type": "renderer", "renderer": "operLogSuccess", "gridSpan": 1},
     {"field": "username", "label": "操作人", "type": "text", "gridSpan": 1},
     {"field": "portal", "label": "端口", "type": "renderer", "renderer": "operLogPortal", "gridSpan": 1},
     {"field": "loginProvider", "label": "登录渠道", "type": "text", "gridSpan": 1},
     {"field": "method", "label": "请求方法", "type": "text", "gridSpan": 1},
     {"field": "path", "label": "请求路径", "type": "text", "gridSpan": 2},
     {"field": "clientIp", "label": "客户端IP", "type": "text", "gridSpan": 1},
     {"field": "durationMs", "label": "耗时", "type": "text", "suffix": " ms", "gridSpan": 1},
     {"field": "traceId", "label": "链路ID", "type": "text", "gridSpan": 2},
     {"field": "userAgent", "label": "User-Agent", "type": "pre", "gridSpan": 2},
     {"field": "params", "label": "请求参数", "type": "pre", "gridSpan": 2},
     {"field": "errorMsg", "label": "异常信息", "type": "pre", "gridSpan": 2}
   ]
 }',
 NULL, 'active', 10, 0, '操作日志只读详情，由操作日志列表的行内「详情」动作打开', 0);

UPDATE `sys_list_config`
SET `actions_json` = '[{"action":"operlog-detail","label":"详情","position":"row","permission":"system:operlog:read","actionType":"form","formKey":"system-operlogs:detail"}]'
WHERE `id` = 1009 AND `resource_code` = 'system-operlogs';
