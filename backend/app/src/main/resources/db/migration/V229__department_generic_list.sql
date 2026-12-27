-- ============================================================================
-- V229：部门管理页切换通用单表列表查询
--
-- 背景：部门管理（system-departments，列表配置 1022）的取数此前指向手写的
--       /organizations/departments/tree——conditions 协议与 query_meta_json
--       （固定过滤/默认排序/前置校验 hook）对它完全不生效，负责人列依赖该接口
--       联表补的 leaderName。本次把取数切到通用列表全量端点（组织架构页 V224
--       同一路径），查询语义收进 sys_list_config：
--         1) endpoint → /system/lists/system-departments/list（paged=false）；
--         2) query_table = sys_department（实体 QueryDefinition.open 白名单）；
--         3) query_meta_json.preGuard = DEPARTMENT_INSTITUTION_GUARD：复刻原
--            resolveInstitution 机构语义（institutionId 必须等于登录机构、空参数
--            回退登录机构、越机构 403；平台管理员可指定任意机构）；defaultSorts
--            沿用原 listDepartmentTree 的三键排序（deptLevel、sortNo、deptCode）；
--         4) query_json 打开关键字（部门名称/编码）与状态筛选，page_json 打开
--            queryConditions，查询面板此前没有（顺带增强）；
--         5) 负责人列 leaderName（联表补名）改为 leaderUserId + options 渲染，
--            经内置数据源 department-leaders 把用户 ID 映射成展示名，同权限面
--            新端点 GET /organizations/departments/leaders；
--         6) 树形结构由前端按 id/parentId 平铺组装（ConfigurableList 已支持，
--            旧嵌套树表端点不受影响，仍供上级部门控件与用户管理使用）。
--
-- 配套代码（同批）：DepartmentEntity 标 @QueryField（deptName/deptCode 关键字、
--   parentId/deptPath 排除）、DepartmentListScopeGuard、权限洞察登记
--   system_department、数据源禁删区间同步到 10。接口绑定由
--   GenericListBindingBootstrap 启动时按 menu_code=system_department 页面下的
--   功能幂等补齐，无需迁移写入。
--
-- 归属：部门是底座能力，本文件须与核心侧
--   cornerstone-core/src/main/resources/cornerstone/migration/V196__department_generic_list.sql
--   的 SQL 内容一字不差。
--
-- 生产兼容自查：纯 DML；endpoint/query_table/query_meta_json/query_json 按
--   resource_code + deleted 幂等整列替换；columns_json/page_json 走 JSON_SET/
--   JSON_REPLACE 增量定位，WHERE 里带 JSON_SEARCH/JSON_EXTRACT 空值守卫，
--   整脚本重放结果一致；无 DDL/CTE/窗口函数/JSON_TABLE/IF()/PREPARE。
-- ============================================================================

UPDATE `sys_list_config`
SET `endpoint` = '/system/lists/system-departments/list',
    `query_table` = 'sys_department',
    `query_meta_json` = '{"preGuard":"DEPARTMENT_INSTITUTION_GUARD","fixedFilters":[],"defaultSorts":[{"field":"deptLevel","order":"asc"},{"field":"sortNo","order":"asc"},{"field":"deptCode","order":"asc"}]}',
    `query_json` = '[{"field":"keyword","label":"名称/编码","placeholder":"请输入部门名称或编码"},{"field":"status","label":"状态","type":"select","options":[{"label":"启用","value":"active"},{"label":"停用","value":"disabled"}]}]'
WHERE `resource_code` = 'system-departments'
  AND `deleted` = 0;

-- 页面设置打开查询协议开关：keyword/状态走统一 conditions 协议（已打开时跳过，可重放）
UPDATE `sys_list_config`
SET `page_json` = JSON_SET(`page_json`, '$.queryConditions', true)
WHERE `resource_code` = 'system-departments'
  AND `deleted` = 0
  AND JSON_VALID(`page_json`)
  AND JSON_EXTRACT(`page_json`, '$.queryConditions') IS NULL;

-- 负责人列：leaderName（依赖专用接口联表字段）→ leaderUserId + options 渲染
-- （optionsLoader 指向内置数据源 department-leaders；按 prop 定位，已改造过时跳过，可重放）
UPDATE `sys_list_config`
SET `columns_json` = JSON_REPLACE(
        `columns_json`,
        CONCAT(JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'leaderName', NULL, '$[*].prop')), '.prop'),
        'leaderUserId',
        CONCAT(JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'leaderName', NULL, '$[*].prop')), '.type'),
        'options',
        CONCAT(JSON_UNQUOTE(JSON_SEARCH(`columns_json`, 'one', 'leaderName', NULL, '$[*].prop')), '.optionsLoader'),
        'department-leaders')
WHERE `resource_code` = 'system-departments'
  AND `deleted` = 0
  AND JSON_VALID(`columns_json`)
  AND JSON_SEARCH(`columns_json`, 'one', 'leaderName', NULL, '$[*].prop') IS NOT NULL;

-- 负责人选项数据源：与部门树同权限面（system_department / system_organization 功能），
-- 只回已挂在负责人位的账号，把列表行的 leaderUserId 映射成展示名
INSERT IGNORE INTO `sys_data_source`
    (`id`, `source_code`, `source_name`, `endpoint`, `method`, `value_key`, `label_key`,
     `param_defs`, `source_type`, `dict_type`, `description`, `status`, `remark`, `deleted`)
VALUES
    (10, 'department-leaders', '部门负责人选项', '/organizations/departments/leaders', 'GET', 'id', 'displayName',
     '[{"name":"institutionId","required":false}]', 'api', NULL,
     '部门负责人下拉选项（机构内已挂负责人位的账号），供部门列表负责人列映射展示名', 'active',
     '内置数据源，对应 /api/organizations/departments/leaders', 0);
