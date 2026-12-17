-- ============================================================================
-- V199：节次明细补查询条件（来源 / 星期 / 类型 / 状态）
--
-- 背景：App「组织与场地 / 节次明细」原先 query_json 为空（V140 种下时传 NULL），
--       多校区 + 整周展开后一屏几十行，只能靠表头排序逐列翻找。本次补四个筛选：
--         - 来源：type=custom，控件由宿主 TimeSlotListView 提供——选项来自配置的
--                 「手工新增」（op=isNull，即 template_id 为空）加当前机构的时段模板（eq）；
--         - 星期 / 状态：静态选项；类型：字典 slot_type。
--       页面是全量模式（page_json.paged=false，GET /organizations/time-slots 返回数组），
--       打开 page_json.queryConditions 后走通用 conditions 协议（JSON 数组字符串）；
--       后端 Service 用 QueryDefinition.open(TimeSlotEntity.class) 整表开放 + 一行
--       QueryConditionSupport.apply，这四项都是普通列，后端没有逐字段代码。
--       机构/校区仍是范围参数，由宿主 fixedParams 强制附加，不进 query_json，整表开放也会跳过。
--
-- 同时把空态文案改成「当前筛选范围」，筛选无结果时不再读成"这个校区没有节次"。
--
-- 归属：节次是教培业务资源，只改 app 侧这一行（V140 种的 1016），无 core 双轨。
--
-- 兼容自查：纯 DML；query_json 整值替换，page_json 只用 JSON_SET 改 emptyText 与
--   queryConditions 两个键（其它键保留）；无 DDL / CTE / 窗口函数 / IF() / PREPARE；
--   WHERE 按唯一 (resource_code, deleted) 命中，整脚本重放结果一致。
-- ============================================================================

UPDATE `sys_list_config`
SET `query_json` = '[
   {"field":"templateId","label":"来源","type":"custom","placeholder":"全部来源","options":[{"label":"手工新增","value":"0","op":"isNull"}]},
   {"field":"weekday","label":"星期","type":"select","placeholder":"全部星期","options":[{"label":"周一","value":"1"},{"label":"周二","value":"2"},{"label":"周三","value":"3"},{"label":"周四","value":"4"},{"label":"周五","value":"5"},{"label":"周六","value":"6"},{"label":"周日","value":"7"}]},
   {"field":"slotType","label":"类型","type":"dict-select","dictType":"slot_type","placeholder":"全部类型"},
   {"field":"status","label":"状态","type":"select","placeholder":"全部状态","options":[{"label":"启用","value":"active"},{"label":"停用","value":"inactive"}]}
 ]',
    `page_json` = JSON_SET(
        COALESCE(NULLIF(`page_json`, ''), JSON_OBJECT()),
        '$.emptyText', '当前筛选范围暂无节次数据。',
        '$.queryConditions', TRUE)
WHERE `resource_code` = 'organization-time-slots'
  AND `deleted` = 0;
