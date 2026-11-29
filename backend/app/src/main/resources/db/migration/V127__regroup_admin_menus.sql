-- ============================================================================
-- V127：管理端菜单二次分组（改名 + 目录拆分 + 机构运营撤诊断页）
--
-- 背景：菜单在 V92/V93 定稿后一路只加不整——V81~V87 把一页拆成多页，
--       V112~V124 又陆续塞进文件、数据字典、接口链路、业务链路、事件等节点，
--       结果「低代码配置」一个二级目录装 11 页、「基础资料」8 页，
--       还混进只给开发排查用的诊断页，机构运营角色也能看到。
--
-- 只动 sys_menu 的 menu_name / parent_id / sort_no / remark 与 sys_role_menu：
--   path 不改——前端路由、本机收藏（只存路径）和旧书签都靠它；
--   menu_code 不改——权限串与代码引用它。
--
-- 结构变化：
--   1) 130「基础资料」收窄成「教学资源」：教师档案 24 / 课程档案 135 / 班型档案 137；
--      新建 158「组织与场地」：校区与学期 20 / 教室管理 131 / 时段模板 21 /
--      节次明细 132 / 校区默认账号 136。
--   2) 13「低代码配置」改名「配置中心」：字典管理 5 / 数据源配置 11 / 列表配置 7 /
--      编号规则 138 / 导航编排 140 / 文件管理 148；
--      新建 157「平台诊断」：表结构字典 150 / 接口链路 151 / 业务链路 152。
--   3) 150「数据字典」改名「表结构字典」，9「功能权限」改名「权限码总览」。
--   4) 153「事件目录」/154「事件阅读台账」从「系统设置」挪到「消息与事项」26。
--   5) 机构运营(110) 撤掉 150/151/152 三个诊断页；148 文件管理保留
--      （上传组件要用 149 的权限码，文件管理页入口对运营也还有用）。
--
-- 授权兜底：新目录 157/158 必须授给"持有其中任一子页面"的角色，
--   否则 buildTree 会把子页提升成顶层散页——入口还在但分组没了，最难排查。
--   157 的补授排除 110：诊断页只留给平台管理员与客户自己显式授过的角色。
--
-- 兼容自查：普通 DML；无 CTE/窗口函数/JSON_TABLE/IF()/PREPARE；不建表不改列；
--   INSERT IGNORE + 按 id 定位的 UPDATE + 幂等 DELETE，可整脚本重放。
-- ============================================================================

-- ---------------------------------------------------------------------------
-- 1) 基础资料 → 教学资源 + 组织与场地
-- ---------------------------------------------------------------------------
UPDATE sys_menu
SET menu_name = '教学资源',
    sort_no = 40,
    remark = '教学资源：教师、课程、班型档案；目录不挂权限码，入口显隐由子页面节点决定'
WHERE id = 130 AND menu_code = 'organization_teaching_resources';

INSERT IGNORE INTO sys_menu (
    id, portal, parent_id, menu_code, menu_name, menu_type, path, component,
    permission_code, icon, sort_no, visible, status, remark, deleted
) VALUES
    (158, 'admin', NULL, 'organization_facility', '组织与场地', 'catalog', NULL, NULL,
     NULL, 'Location', 45, 1, 'active',
     '组织与场地：校区、教室、时段与校区默认账号；目录不挂权限码，入口显隐由子页面节点决定', 0);

-- 新目录先授给持有其中任一子页面的角色，再挪页面
INSERT IGNORE INTO sys_role_menu (id, role_id, menu_id, deleted)
SELECT DISTINCT 1580000 + rm.role_id, rm.role_id, 158, 0
FROM sys_role_menu rm
WHERE rm.deleted = 0
  AND rm.menu_id IN (20, 131, 21, 132, 136);

UPDATE sys_menu SET parent_id = 158, sort_no = 10 WHERE id = 20 AND menu_code = 'organization_campus';
UPDATE sys_menu SET parent_id = 158, sort_no = 20 WHERE id = 131 AND menu_code = 'organization_classrooms';
UPDATE sys_menu SET parent_id = 158, sort_no = 30 WHERE id = 21 AND menu_code = 'organization_time_slots';
UPDATE sys_menu SET parent_id = 158, sort_no = 40 WHERE id = 132 AND menu_code = 'organization_time_slot_list';
UPDATE sys_menu SET parent_id = 158, sort_no = 50 WHERE id = 136 AND menu_code = 'organization_campus_accounts';

-- 教学资源保留下来的三张页面重排序号
UPDATE sys_menu SET sort_no = 10 WHERE id = 24 AND menu_code = 'education_teachers';
UPDATE sys_menu SET sort_no = 20 WHERE id = 135 AND menu_code = 'education_courses';
UPDATE sys_menu SET sort_no = 30 WHERE id = 137 AND menu_code = 'education_class_types';

-- ---------------------------------------------------------------------------
-- 2) 低代码配置 → 配置中心 + 平台诊断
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

-- 机构运营撤掉三个诊断页（150/151/152）；目录 13 与文件管理 148 保留
DELETE FROM sys_role_menu
WHERE role_id = 110 AND menu_id IN (150, 151, 152);

-- ---------------------------------------------------------------------------
-- 3) 事件目录 / 事件阅读台账并入消息与事项
-- ---------------------------------------------------------------------------
-- 先补父目录 26：持有这两个页面的角色若没勾 26，挪过去后会变成顶层散页。
-- 已经持有 26 的角色跳过，避免 INSERT IGNORE 在 Flyway 日志里刷重复键警告。
INSERT IGNORE INTO sys_role_menu (id, role_id, menu_id, deleted)
SELECT DISTINCT 2600000 + rm.role_id, rm.role_id, 26, 0
FROM sys_role_menu rm
LEFT JOIN sys_role_menu has_parent
    ON has_parent.role_id = rm.role_id
   AND has_parent.menu_id = 26
   AND has_parent.deleted = 0
WHERE rm.deleted = 0
  AND rm.menu_id IN (153, 154)
  AND has_parent.id IS NULL;

UPDATE sys_menu SET parent_id = 26, sort_no = 30 WHERE id = 153 AND menu_code = 'system_message_type';
UPDATE sys_menu SET parent_id = 26, sort_no = 40 WHERE id = 154 AND menu_code = 'system_message_ledger';

-- ---------------------------------------------------------------------------
-- 4) 两个易混页面改名
-- ---------------------------------------------------------------------------
UPDATE sys_menu
SET menu_name = '表结构字典',
    remark = '库表结构与字段含义的只读视图；枚举值在「字典管理」，不在这里。结构只读，改结构一律走 Flyway'
WHERE id = 150 AND menu_code = 'system_schema_dictionary';

UPDATE sys_menu
SET menu_name = '权限码总览',
    remark = '权限码与受控接口总览；只读，两个接口仅需登录'
WHERE id = 9 AND menu_code = 'system_permission_overview';
