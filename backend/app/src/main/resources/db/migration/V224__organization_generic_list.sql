-- ============================================================================
-- V224：组织架构页切换通用单表列表查询
--
-- 背景：组织架构（system-organizations，列表配置 1021）的查询条件此前配在
--       query_json 里，但 endpoint 指向手写的 /organizations/institutions/tree——
--       那个接口只认 @RequestParam keyword 一个参数，conditions 协议与
--       query_meta_json（固定过滤/默认排序/前置校验 hook）对它完全不生效，
--       表现为「查询配置了也没用」。本次把取数切到通用列表全量端点，查询语义
--       收进 sys_list_config（query_table + query_meta_json + queryConditions）：
--         1) endpoint → /system/lists/system-organizations/list（paged=false）；
--         2) query_table = sys_institution（实体 QueryDefinition.open 白名单）；
--         3) query_meta_json.preGuard = INSTITUTION_TREE_GUARD：非平台管理员按
--            org_path 前缀只返回本节点及子树，对齐原树接口的可见范围语义；
--            defaultSorts 沿用原 buildTree 的层内排序（sortNo、orgCode）；
--         4) page_json 打开 queryConditions，keyword/类型/状态走统一查询协议；
--         5) 树形结构由前端按 id/parentId 平铺组装（ConfigurableList 已支持，
--            旧嵌套树表端点不受影响）。
--
-- 配套代码（同批）：InstitutionEntity 标 @QueryField（orgName/orgCode 关键字、
--   parentId/orgPath 排除）、InstitutionTreeScopeGuard、权限洞察登记
--   system_organization。接口绑定由 GenericListBindingBootstrap 启动时按
--   menu_code=system_organization 页面下的功能幂等补齐，无需迁移写入。
--
-- 归属：组织是底座能力，本文件须与核心侧
--   cornerstone-core/src/main/resources/cornerstone/migration/V191__organization_generic_list.sql
--   的 SQL 内容一字不差。
--
-- 生产兼容自查：纯 DML；UPDATE 按 resource_code + deleted 幂等，整脚本重放结果一致；
--   无 DDL/CTE/窗口函数/JSON_TABLE/IF()/PREPARE。
-- ============================================================================

UPDATE `sys_list_config`
SET `endpoint` = '/system/lists/system-organizations/list',
    `query_table` = 'sys_institution',
    `query_meta_json` = '{"preGuard":"INSTITUTION_TREE_GUARD","fixedFilters":[],"defaultSorts":[{"field":"sortNo","order":"asc"},{"field":"orgCode","order":"asc"}]}',
    `query_json` = '[{"field":"keyword","label":"名称/编码","placeholder":"请输入组织名称或编码"},{"field":"orgType","label":"类型","type":"select","options":[{"label":"集团","value":"GROUP"},{"label":"企业","value":"COMPANY"},{"label":"分支机构","value":"BRANCH"}]},{"field":"status","label":"状态","type":"select","options":[{"label":"启用","value":"active"},{"label":"停用","value":"disabled"}]}]',
    `page_json` = '{"paged":false,"tree":true,"queryConditions":true,"childrenField":"children","defaultExpandAll":true,"rowKey":"id","displayField":"orgName","selectable":true,"emptyText":"暂无组织","description":"组织即企业层级：顶级组织是集团或独立企业，下级可以是子公司、分公司。改上级会整棵子树一起移动，层级与路径自动重算；上级不能选自己或自己的下级。组织树只允许平台管理员维护，删除前会检查下级、部门、用户与业务数据。"}'
WHERE `resource_code` = 'system-organizations'
  AND `deleted` = 0;
