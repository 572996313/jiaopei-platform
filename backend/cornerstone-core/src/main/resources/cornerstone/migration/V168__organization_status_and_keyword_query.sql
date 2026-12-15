-- ============================================================================
-- V185：组织架构状态收敛为「启用/停用」，并补组织名称查询
--
-- 背景：组织架构页的状态原带「草稿」，与现场口径不一致——组织只有启用、停用两态。
--       本次把列表列与新增/编辑弹窗的状态选项收敛为两态、默认启用；同时给列表
--       顶部补「组织名称」查询条件（keyword，/organizations/institutions/tree 已
--       同步支持，命中节点连同其祖先一起返回，保证树结构不断）。
--
-- 落库内容：
--   1) 存量 status='draft' 归一为 active：草稿此前在数据范围判定里就按「非停用」
--      处理（OrgRoleDataScopeDimension 只把 disabled 当停用），归一不改变可见性；
--   2) sys_institution.status 建库默认值改为 active，列注释同步收敛；
--   3) 列表配置 1021（system-organizations）的状态列映射与查询条件；
--   4) 表单配置 101032（system-organizations:dialog）的状态选项与默认值。
--
-- 归属：组织是底座能力，本文件须与核心侧
--   cornerstone-core/src/main/resources/cornerstone/migration/V168__organization_status_and_keyword_query.sql
--   的 SQL 内容一字不差。
--
-- 生产兼容自查：纯 DML + 普通 MODIFY COLUMN；字符列显式 COLLATE，列注释中文；
--   无 CTE/窗口函数/JSON_TABLE/IF()/PREPARE/MariaDB IF EXISTS；UPDATE 按唯一键幂等。
-- ============================================================================

-- 草稿状态取消：存量草稿组织按「启用」处理（草稿原本就算非停用，行为不变）
UPDATE `sys_institution`
SET `status` = 'active'
WHERE `status` = 'draft';

ALTER TABLE `sys_institution`
  MODIFY COLUMN `status` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'active'
  COMMENT '状态 active启用,disabled停用';

-- 组织架构列表：状态列去掉草稿映射；查询区补组织名称
UPDATE `sys_list_config`
SET `columns_json` = '[
   {"prop":"orgName","label":"组织名称","minWidth":220,"fixed":"left","showOverflowTooltip":true},
   {"prop":"orgCode","label":"组织编码","width":160},
   {"prop":"orgType","label":"类型","width":100,"type":"map","valueMap":{"GROUP":"集团","COMPANY":"企业","BRANCH":"分支机构"}},
   {"prop":"orgLevel","label":"层级","width":80},
   {"prop":"sortNo","label":"排序","width":80},
   {"prop":"status","label":"状态","width":100,"type":"map","valueMap":{"active":"启用","disabled":"停用"},"tagTypeMap":{"active":"success","disabled":"info"}},
   {"prop":"remark","label":"备注","minWidth":180}
 ]',
    `query_json` = '[{"field":"keyword","label":"组织名称","placeholder":"请输入组织名称"}]'
WHERE `resource_code` = 'system-organizations'
  AND `deleted` = 0;

-- 组织新增/编辑弹窗：状态只保留启用/停用，默认启用
UPDATE `sys_form_config`
SET `config_json` = '{
   "labelWidth": "auto",
   "labelPosition": "top",
   "gridColumns": 2,
   "fields": [
     {"field":"parentId","label":"上级组织","type":"custom","defaultValue":null,"placeholder":"不选则为顶级组织"},
     {"field":"orgName","label":"组织名称","type":"input","required":true,"maxlength":128,"placeholder":"请输入组织名称"},
     {"field":"orgCode","label":"组织编码","type":"input","disabledOn":["edit"],"maxlength":64,"placeholder":"留空自动生成"},
     {"field":"orgType","label":"组织类型","type":"select","defaultValue":"COMPANY","options":[{"label":"集团","value":"GROUP"},{"label":"企业","value":"COMPANY"},{"label":"分支机构","value":"BRANCH"}]},
     {"field":"sortNo","label":"排序","type":"number","defaultValue":0,"min":0,"max":99999},
     {"field":"status","label":"状态","type":"select","defaultValue":"active","options":[{"label":"启用","value":"active"},{"label":"停用","value":"disabled"}]},
     {"field":"contactName","label":"联系人","type":"input","maxlength":64,"placeholder":"请输入联系人"},
     {"field":"contactPhone","label":"联系电话","type":"input","maxlength":32,"placeholder":"请输入联系电话"},
     {"field":"address","label":"地址","type":"input","gridSpan":2,"maxlength":255,"placeholder":"请输入地址"},
     {"field":"remark","label":"备注","type":"textarea","gridSpan":2,"rows":3,"maxlength":500,"placeholder":"补充组织说明"}
   ]
 }'
WHERE `form_key` = 'system-organizations:dialog'
  AND `deleted` = 0;
