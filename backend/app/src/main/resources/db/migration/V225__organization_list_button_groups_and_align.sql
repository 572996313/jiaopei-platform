-- ============================================================================
-- V225：组织架构列表落地按钮分区与数值列对齐
--
-- 背景：列表页统一改版方案 A+（工具栏分区 + 列对齐规范）落地后，组织架构页
--       （system-organizations，列表配置 1021）作为示例页补齐配置：
--         1) 按钮按 group 分区：新增顶级组织 → primary 主操作区（最左独立主按钮），
--            新增下级 / 编辑 / 删除 → inline 连体按钮组；buttonType 只管样式，
--            selectionMode 只管启用/禁用，不再承担位置语义；
--         2) 列对齐：层级（orgLevel）、排序号（sortNo）是纯文本数值列，自动推导只能
--            落到左对齐，按列配置规范显式补 "align":"right"。
--
-- 幂等护栏：按 resource_code + deleted 定位，JSON_VALID + 动作名/列 prop + 目标键
--   为空三重护栏；存量库管理员改过配置或已补过键时不命中，整脚本重放结果一致。
--
-- 配套代码（同批）：ConfigurableList 工具栏 group/groupLabel 分区渲染与连体按钮组、
--   查询面板、resolveColumnAlign 自动对齐、列设置与空结果态；ListConfigEditor 的
--   分区/菜单名编辑与对齐下拉「跟随类型（自动）」；后端 validateActions 校验 group。
--
-- 归属：组织是底座能力，本文件须与核心侧
--   cornerstone-core/src/main/resources/cornerstone/migration/V192__organization_list_button_groups_and_align.sql
--   的 SQL 内容一字不差。
--
-- 生产兼容自查：纯 DML + JSON_SET；不使用 CTE/窗口函数/JSON_TABLE/IF()/PREPARE/
--   MariaDB IF EXISTS；MySQL 8.x 均可执行。
-- ============================================================================

-- 1) 新增顶级组织：primary 主操作区（最左独立按钮）
UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`, '$[0].group', 'primary')
WHERE `resource_code` = 'system-organizations'
  AND `deleted` = 0
  AND JSON_VALID(`actions_json`)
  AND JSON_UNQUOTE(JSON_EXTRACT(`actions_json`, '$[0].action')) = 'org-create-root'
  AND JSON_EXTRACT(`actions_json`, '$[0].group') IS NULL;

-- 2) 新增下级：inline 连体按钮组
UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`, '$[1].group', 'inline')
WHERE `resource_code` = 'system-organizations'
  AND `deleted` = 0
  AND JSON_VALID(`actions_json`)
  AND JSON_UNQUOTE(JSON_EXTRACT(`actions_json`, '$[1].action')) = 'org-create-child'
  AND JSON_EXTRACT(`actions_json`, '$[1].group') IS NULL;

-- 3) 编辑：inline 连体按钮组
UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`, '$[2].group', 'inline')
WHERE `resource_code` = 'system-organizations'
  AND `deleted` = 0
  AND JSON_VALID(`actions_json`)
  AND JSON_UNQUOTE(JSON_EXTRACT(`actions_json`, '$[2].action')) = 'org-edit'
  AND JSON_EXTRACT(`actions_json`, '$[2].group') IS NULL;

-- 4) 删除：inline 连体按钮组（danger 在连体组内自适应为危险幽灵样式）
UPDATE `sys_list_config`
SET `actions_json` = JSON_SET(`actions_json`, '$[3].group', 'inline')
WHERE `resource_code` = 'system-organizations'
  AND `deleted` = 0
  AND JSON_VALID(`actions_json`)
  AND JSON_UNQUOTE(JSON_EXTRACT(`actions_json`, '$[3].action')) = 'org-delete'
  AND JSON_EXTRACT(`actions_json`, '$[3].group') IS NULL;

-- 5) 层级列：纯文本数值列，显式右对齐
UPDATE `sys_list_config`
SET `columns_json` = JSON_SET(`columns_json`, '$[3].align', 'right')
WHERE `resource_code` = 'system-organizations'
  AND `deleted` = 0
  AND JSON_VALID(`columns_json`)
  AND JSON_UNQUOTE(JSON_EXTRACT(`columns_json`, '$[3].prop')) = 'orgLevel'
  AND JSON_EXTRACT(`columns_json`, '$[3].align') IS NULL;

-- 6) 排序列：纯文本数值列，显式右对齐
UPDATE `sys_list_config`
SET `columns_json` = JSON_SET(`columns_json`, '$[4].align', 'right')
WHERE `resource_code` = 'system-organizations'
  AND `deleted` = 0
  AND JSON_VALID(`columns_json`)
  AND JSON_UNQUOTE(JSON_EXTRACT(`columns_json`, '$[4].prop')) = 'sortNo'
  AND JSON_EXTRACT(`columns_json`, '$[4].align') IS NULL;
