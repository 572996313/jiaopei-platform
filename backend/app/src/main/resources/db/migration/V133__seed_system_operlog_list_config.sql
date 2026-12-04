-- ============================================================================
-- V133：操作日志改为可配置列表（sys_list_config 新增一行）
--
-- 背景：操作日志页原为手写表格 + 手写筛选 + 手写分页，本次改为「配置 + 几十行宿主」。
--       日志只读，没有新增/编辑/删除；行上「详情」打开右侧抽屉，
--       抽屉里的 traceId / User-Agent / 请求参数 / 异常信息是长字段，不进表格。
--
-- 归属：操作日志是底座概念（sys_oper_log），core 基线里有一份镜像
--       （cornerstone/migration/V129__seed_system_operlog_list_config.sql），
--       本仓库只加载 app 侧 db/migration。镜像与本文一致，仅「端口」筛选项少了
--       学生端/家长端——那两个端口由本项目 PortalResolver 扩展，底座基线不认识。
--
-- 时间筛选：OperLogPageQuery 的 beginTime/endTime 是 yyyy-MM-dd HH:mm:ss 字符串，
--           query_json 用 datetimerange + valueFormat=YYYY-MM-DD HH:mm:ss，
--           两个值分别作为 beginTime / endTime 两个平铺参数发出。
--
-- 兼容自查：纯 DML，无 DDL、无 CTE/窗口函数/IF()/PREPARE；INSERT IGNORE + 显式 id，
--          唯一键 (resource_code, deleted)，整脚本重放结果一致。
--          id 取 1009：接在 1004~1008 之后顺延。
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
   {"field":"portal","label":"端口","type":"select","operator":"eq","placeholder":"全部","options":[{"label":"管理后台","value":"admin"},{"label":"学生端","value":"student"},{"label":"家长端","value":"parent"}]},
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
