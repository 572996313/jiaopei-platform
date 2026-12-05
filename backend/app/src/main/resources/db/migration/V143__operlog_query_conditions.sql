-- ============================================================================
-- V143：操作日志列表查询改走 conditions（配合实体注解驱动查询）
--
-- 背景：操作日志服务端不再维护手写排序/条件白名单，改为读 OperLogEntity 上的
--       @QueryField 注解；前端 OperLogView 打开 queryConditions 后，本次取数的所有
--       筛选项（含 eq）统一并入 conditions JSON，不再发送平铺参数。
--       原 username/operation 由后端统一 LIKE，现改为显式 contains；
--       时间区间由 beginTime/endTime 平铺参数改为 createdAt 的 gte/lte 两条条件。
--
-- 归属：操作日志是底座概念，core 基线有镜像
--       （cornerstone/migration/V132__operlog_query_conditions.sql），本仓库只加载 app 侧。
--       镜像与本文件正文一致，仅迁移编号不同。
--
-- 幂等：只在 query_json 仍含旧 beginTime 平铺参数时更新；重复执行第二次无匹配。
--       若管理员已手工改掉时间字段，则保留其配置，不覆盖。
-- 注意：本迁移与前端 OperLogView 的 queryConditions=true 必须同批上线；
--       只升后端不升前端会让旧平铺参数失效（表现为筛选项不生效），
--       只升前端不升后端会让 conditions 被忽略，二者都要避免半发布。
--
-- 兼容自查：纯 DML，无 DDL、无 CTE/窗口函数/IF()/PREPARE；条件带 deleted=0。
-- ============================================================================

UPDATE `sys_list_config`
SET `query_json` = '[
   {"field":"username","label":"操作人","type":"input","operator":"contains","placeholder":"账号"},
   {"field":"actionType","label":"操作类型","type":"select","operator":"eq","placeholder":"全部","options":[{"label":"新增","value":"CREATE"},{"label":"修改","value":"UPDATE"},{"label":"删除","value":"DELETE"},{"label":"登录","value":"LOGIN"},{"label":"登出","value":"LOGOUT"},{"label":"其他","value":"OTHER"}]},
   {"field":"portal","label":"端口","type":"select","operator":"eq","placeholder":"全部","options":[{"label":"管理后台","value":"admin"},{"label":"学生端","value":"student"},{"label":"家长端","value":"parent"}]},
   {"field":"loginProvider","label":"登录渠道","type":"input","operator":"eq","placeholder":"password / wechat_miniapp"},
   {"field":"operation","label":"操作名称","type":"input","operator":"contains","placeholder":"模糊匹配操作名"},
   {"field":"success","label":"状态","type":"select","operator":"eq","placeholder":"全部","options":[{"label":"成功","value":"true"},{"label":"失败","value":"false"}]},
   {"field":"createdAt","label":"时间范围","type":"datetimerange","operator":"eq","valueFormat":"YYYY-MM-DD HH:mm:ss","placeholder":"开始时间"}
 ]',
    `updated_at` = CURRENT_TIMESTAMP
WHERE `resource_code` = 'system-operlogs'
  AND `deleted` = 0
  AND `query_json` LIKE '%"field":"beginTime"%';
