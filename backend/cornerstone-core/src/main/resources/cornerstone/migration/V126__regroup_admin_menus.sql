-- ============================================================================
-- V126：管理端「系统设置」菜单二次分组（底座基线侧）
--
-- 双轨：本文件是底座基线侧的那份；教培侧真正执行的文件含业务目录拆分，见
--   backend/app/src/main/resources/db/migration/V127__regroup_admin_menus.sql
-- 这里只搬底座自有的系统设置节点，业务目录（教学资源/组织与场地/消息与事项）
-- 不属于底座基线。
--
-- 结构变化：
--   1) 13「低代码配置」改名「配置中心」：字典管理 5 / 数据源配置 11 / 列表配置 7 /
--      编号规则 138 / 导航编排 140 / 文件管理 148；
--      新建 157「平台诊断」：表结构字典 150 / 接口链路 151 / 业务链路 152。
--   2) 150「数据字典」改名「表结构字典」，9「功能权限」改名「权限码总览」。
--   3) 诊断页只留给平台管理员：撤掉预设角色 110 的 150/151/152；
--      客户自己授过的其他角色保持原样（先补授新目录 157，避免子页被提升成散页）。
--
-- 只动 menu_name / parent_id / sort_no / remark 与 sys_role_menu：
--   path 不改（前端路由与旧书签），menu_code 不改（权限串与代码引用）。
--
-- 兼容自查：普通 DML；无 CTE/窗口函数/JSON_TABLE/IF()/PREPARE；不建表不改列；
--   INSERT IGNORE + 按 id 定位的 UPDATE + 幂等 DELETE，可整脚本重放。
-- ============================================================================

-- ---------------------------------------------------------------------------
-- 1) 低代码配置 → 配置中心 + 平台诊断
-- ---------------------------------------------------------------------------
UPDATE sys_menu
SET menu_name = '配置中心',
    sort_no = 120,
    remark = '按页面装配的元数据与文件配置：字典、数据源、列表、编号、导航、文件；目录不挂权限码'
WHERE id = 13 AND menu_code = 'system_lowcode_config';

INSERT IGNORE INTO sys_menu (
    id, portal, parent_id, menu_code, menu_name, menu_type, path, component,
    permission_code, icon, sort_no, visible, status, remark, deleted
) VALUES
    (157, 'admin', 1, 'system_platform_diagnostics', '平台诊断', 'catalog', NULL, NULL,
     NULL, 'DataAnalysis', 125, 1, 'active',
     '表结构、接口链路与单据链路：开发排查用；目录不挂权限码，默认只授平台管理员', 0);

-- 新目录先授给持有其中任一子页面的角色（排除 110），再挪页面
INSERT IGNORE INTO sys_role_menu (id, role_id, menu_id, deleted)
SELECT DISTINCT 1570000 + rm.role_id, rm.role_id, 157, 0
FROM sys_role_menu rm
WHERE rm.deleted = 0
  AND rm.role_id <> 110
  AND rm.menu_id IN (150, 151, 152);

UPDATE sys_menu SET parent_id = 157, sort_no = 10 WHERE id = 150 AND menu_code = 'system_schema_dictionary';
UPDATE sys_menu SET parent_id = 157, sort_no = 20 WHERE id = 151 AND menu_code = 'system_endpoint_chain';
UPDATE sys_menu SET parent_id = 157, sort_no = 30 WHERE id = 152 AND menu_code = 'system_document_lineage';

-- 配置中心保留的六张页面重排序号
UPDATE sys_menu SET sort_no = 10 WHERE id = 5 AND menu_code = 'system_dicts';
UPDATE sys_menu SET sort_no = 20 WHERE id = 11 AND menu_code = 'system_data_sources';
UPDATE sys_menu SET sort_no = 30 WHERE id = 7 AND menu_code = 'system_list_configs';
UPDATE sys_menu SET sort_no = 40 WHERE id = 138 AND menu_code = 'system_code_rules';
UPDATE sys_menu SET sort_no = 50 WHERE id = 140 AND menu_code = 'system_navigation';
UPDATE sys_menu SET sort_no = 60 WHERE id = 148 AND menu_code = 'system_file';

-- 撤掉预设机构运营角色 110 的三个诊断页；目录 13 与文件管理 148 保留
DELETE FROM sys_role_menu
WHERE role_id = 110 AND menu_id IN (150, 151, 152);

-- ---------------------------------------------------------------------------
-- 2) 两个易混页面改名
-- ---------------------------------------------------------------------------
UPDATE sys_menu
SET menu_name = '表结构字典',
    remark = '库表结构与字段含义的只读视图；枚举值在「字典管理」，不在这里。结构只读，改结构一律走 Flyway'
WHERE id = 150 AND menu_code = 'system_schema_dictionary';

UPDATE sys_menu
SET menu_name = '权限码总览',
    remark = '权限码与受控接口总览；只读，两个接口仅需登录'
WHERE id = 9 AND menu_code = 'system_permission_overview';
