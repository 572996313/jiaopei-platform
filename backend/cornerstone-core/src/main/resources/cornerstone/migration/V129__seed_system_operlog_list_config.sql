-- ============================================================================
-- V129：操作日志改为可配置列表（底座基线镜像）
--
-- 操作日志是底座概念（sys_oper_log），app 侧 V133 已种同一行；
-- 本脚本供全新项目把 cornerstone.flyway.locations 指到 cornerstone/migration 时
-- 直接获得同样的列表配置。id / resource_code / endpoint / 列 / 操作按钮 / 文案与
-- app 侧一致，**唯一有意差异**在「端口」筛选项：底座只认识 admin（其余端口由各项目
-- 自己注册 PortalResolver 决定，见 audit-migration/V100 的 portal 字段注释），
-- 故这里只列「管理后台」，学生端/家长端由 app 侧 V133 追加。
--
-- 时间筛选：OperLogPageQuery 的 beginTime/endTime 是 yyyy-MM-dd HH:mm:ss 字符串，
--           query_json 用 datetimerange + valueFormat=YYYY-MM-DD HH:mm:ss，
--           两个值分别作为 beginTime / endTime 两个平铺参数发出。
--
-- 兼容自查：纯 DML，无 DDL、无 CTE/窗口函数/IF()/PREPARE；INSERT IGNORE + 显式 id，
--          唯一键 (resource_code, deleted)，整脚本重放结果一致。
-- ============================================================================

INSERT IGNORE INTO `sys_list_config`
    (`id`, `resource_code`, `resource_name`, `endpoint`, `page_size`,
     `columns_json`, `query_json`, `actions_json`, `form_json`, `page_json`, `dialog_json`,
     `status`, `remark`, `deleted`)
VALUES
(1009, 'system-operlogs', '操作日志', '/system/operlogs', 20,
 '[
   {"prop":"createdAt","label":"操作时间","width":170,"sortable":true,"type":"datetime"},
   {"prop":"operation","label":"操作名称","minWidth":140,"sortable":true,"showOverflowTooltip":true},
   {"prop":"username","label":"操作人","width":120,"sortable":true,"renderer":"operLogOperator"},
   {"prop":"portal","label":"端口","width":90,"sortable":true,"renderer":"operLogPortal"},
   {"prop":"actionType","label":"类型","width":90,"sortable":true,"renderer":"operLogActionType"},
   {"prop":"loginProvider","label":"登录渠道","width":120},
   {"prop":"method","label":"方法","width":80,"sortable":true},
   {"prop":"path","label":"请求路径","minWidth":180,"sortable":true,"showOverflowTooltip":true},
   {"prop":"clientIp","label":"IP","width":130,"sortable":true,"showOverflowTooltip":true},
   {"prop":"durationMs","label":"耗时(ms)","width":90,"align":"right","sortable":true},
   {"prop":"success","label":"状态","width":80,"sortable":true,"renderer":"operLogSuccess"}
 ]',
 '[
   {"field":"username","label":"操作人","type":"input","operator":"eq","placeholder":"账号"},
   {"field":"actionType","label":"操作类型","type":"select","operator":"eq","placeholder":"全部","options":[{"label":"新增","value":"CREATE"},{"label":"修改","value":"UPDATE"},{"label":"删除","value":"DELETE"},{"label":"登录","value":"LOGIN"},{"label":"登出","value":"LOGOUT"},{"label":"其他","value":"OTHER"}]},
   {"field":"portal","label":"端口","type":"select","operator":"eq","placeholder":"全部","options":[{"label":"管理后台","value":"admin"}]},
   {"field":"loginProvider","label":"登录渠道","type":"input","operator":"eq","placeholder":"password / wechat_miniapp"},
   {"field":"operation","label":"操作名称","type":"input","operator":"eq","placeholder":"模糊匹配操作名"},
   {"field":"success","label":"状态","type":"select","operator":"eq","placeholder":"全部","options":[{"label":"成功","value":"true"},{"label":"失败","value":"false"}]},
   {"field":"beginTime","fieldEnd":"endTime","label":"时间范围","type":"datetimerange","operator":"eq","valueFormat":"YYYY-MM-DD HH:mm:ss","placeholder":"开始时间"}
 ]',
 '[
   {"action":"operlog-detail","label":"详情","position":"row","permission":"system:operlog:read","actionType":"custom"}
 ]',
 NULL,
 '{"emptyText":"当前筛选范围下暂无操作日志。","description":"操作日志只记录写操作与登录，查询本身不入库。手机号、身份证、银行卡等敏感信息已脱敏展示，日志中不保留可还原的明文；链路 ID 可直接用于检索后端日志。"}',
 NULL,
 'active', '系统-操作日志列表（配置化）', 0);
