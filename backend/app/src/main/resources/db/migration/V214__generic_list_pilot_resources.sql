-- ============================================================================
-- V214：首批简单单表列表切换通用查询
--
-- 范围：校区、教室、学期、班型、收费项目 5 个全量数组列表，走
--       /system/lists/{resourceCode}/list（分页/全量由 page_json.paged 决定）。
--       查询表、数据范围资源键、固定过滤、默认排序、前置校验 hook 全部落到
--       sys_list_config 的 query_table / data_scope_resource_key / query_meta_json。
--
-- 口径：
--   1) 校区：ORG_SCOPE（登录机构收窄、平台管理员可跨机构）+ jp_campus 数据范围；
--   2) 教室：前置校验 hook CLASSROOM_CAMPUS_GUARD（机构归属、校区归属、无校区返回空）
--      + jp_classroom 数据范围；
--   3) 学期/班型：保持原行为，仅按请求参数 institutionId 等值收窄，不做数据范围；
--      收费项目：ORG_SCOPE（登录机构收窄、平台管理员可跨机构）+ status 等值收窄；
--   4) legacyEndpoint 保留旧接口路径，供启动时把旧接口的功能绑定迁移到通用列表资源；
--   5) 旧接口暂不下线，前端列表配置 endpoint 先切通用路径，便于回滚。
--
-- 兼容自查：纯 DML；无 DDL / CTE / 窗口函数 / IF() / PREPARE；WHERE 按唯一
--   resource_code 命中，整脚本重放结果一致。
-- ============================================================================

UPDATE `sys_list_config`
SET `endpoint` = '/system/lists/organization-campuses/list',
    `query_table` = 'jp_campus',
    `data_scope_resource_key` = 'jp_campus',
    `query_meta_json` = '{"legacyEndpoint":"/organizations/campuses","fixedFilters":[{"type":"ORG_SCOPE"}],"defaultSorts":[{"field":"sortNo","order":"asc"},{"field":"campusCode","order":"asc"}]}'
WHERE `resource_code` = 'organization-campuses'
  AND `deleted` = 0;

UPDATE `sys_list_config`
SET `endpoint` = '/system/lists/organization-classrooms/list',
    `query_table` = 'jp_classroom',
    `data_scope_resource_key` = 'jp_classroom',
    `query_meta_json` = '{"legacyEndpoint":"/organizations/classrooms","fixedFilters":[],"preGuard":"CLASSROOM_CAMPUS_GUARD","defaultSorts":[{"field":"campusId","order":"asc"},{"field":"classroomCode","order":"asc"}]}'
WHERE `resource_code` = 'organization-classrooms'
  AND `deleted` = 0;

UPDATE `sys_list_config`
SET `endpoint` = '/system/lists/organization-terms/list',
    `query_table` = 'jp_term',
    `data_scope_resource_key` = NULL,
    `query_meta_json` = '{"legacyEndpoint":"/organizations/terms","fixedFilters":[{"type":"PARAM_EQ","param":"institutionId","field":"institutionId","valueType":"LONG"}],"defaultSorts":[{"field":"academicYear","order":"desc"},{"field":"startDate","order":"asc"}]}'
WHERE `resource_code` = 'organization-terms'
  AND `deleted` = 0;

UPDATE `sys_list_config`
SET `endpoint` = '/system/lists/education-class-types/list',
    `query_table` = 'jp_class_type',
    `data_scope_resource_key` = NULL,
    `query_meta_json` = '{"legacyEndpoint":"/education/class-types","fixedFilters":[{"type":"PARAM_EQ","param":"institutionId","field":"institutionId","valueType":"LONG"}],"defaultSorts":[{"field":"institutionId","order":"asc"},{"field":"typeCode","order":"asc"}]}'
WHERE `resource_code` = 'education-class-types'
  AND `deleted` = 0;

UPDATE `sys_list_config`
SET `endpoint` = '/system/lists/education-fee-items/list',
    `query_table` = 'jp_fee_item',
    `data_scope_resource_key` = NULL,
    `query_meta_json` = '{"legacyEndpoint":"/education/fee-items","fixedFilters":[{"type":"ORG_SCOPE","subject":"收费项目"},{"type":"PARAM_EQ","param":"status","field":"status","valueType":"STRING"}],"defaultSorts":[{"field":"sortNo","order":"asc"}]}'
WHERE `resource_code` = 'education-fee-items'
  AND `deleted` = 0;
