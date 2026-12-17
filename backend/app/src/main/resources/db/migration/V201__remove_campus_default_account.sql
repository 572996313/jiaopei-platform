-- ============================================================================
-- V201：下线「校区默认账号」功能
--
-- 背景：工作台改由角色绑定卡片后，默认校区不再承担"登录后看哪个机构/校区"的职责；
--   用户直接在横幅的校区芯片上自己选范围即可，管理员按校区维护默认账号的页面已无使用场景。
--   本迁移把页面、菜单授权与偏好机制一起删干净，避免留下"没人能维护、却仍在决定初值"的隐藏逻辑。
--
-- 删除范围：
--   1) 菜单节点 136（organization_campus_accounts）软删，并清掉角色的菜单授权；
--   2) 页面功能（sys_feature）里属于该页面的功能行与接口绑定、角色功能授权；
--      其中该控制器的写接口曾被按 organization:write 粗绑到全部组织写功能上，按 handler_key 一并清掉；
--   3) 校区/学期列表配置说明里指向「校区默认账号」的句子；
--   4) 偏好表 jp_user_campus_pref（无入向外键，删账号的 1451 清理监听器已随本功能删除）。
--
-- 生产兼容自查：
--   1) 纯 DML + 标准 DROP TABLE IF EXISTS，无 CTE/窗口函数/JSON_TABLE/IF()/MariaDB 方言；
--   2) 删除均带明确条件，重复执行结果一致；sys_feature 按 page_menu_id 清，不按共享的
--      legacy_permission_code 清，避免误删其余组织写功能（organization:write 仍由其它页面共用）；
--   3) 只动本功能自己的菜单、功能与表，organization:read/write 权限码本身保留。
-- ============================================================================

-- 1) 清掉该控制器曾绑到组织写功能上的接口行（18 条 organization:write 功能各绑一份）
DELETE FROM sys_feature_api
WHERE handler_key LIKE '%UserCampusPrefController#%';

-- 2) 清掉页面 136 的功能授权、接口绑定与功能定义
DELETE FROM sys_role_feature
WHERE feature_id IN (SELECT id FROM sys_feature WHERE page_menu_id = 136);

DELETE FROM sys_feature_api
WHERE feature_id IN (SELECT id FROM sys_feature WHERE page_menu_id = 136);

DELETE FROM sys_feature
WHERE page_menu_id = 136;

-- 3) 菜单节点软删 + 清角色授权（V62/V109 同一口径：节点不硬删，授权关系直接删）
UPDATE sys_menu
SET deleted = 1,
    status = 'inactive',
    remark = '已下线：默认校区不再参与范围初值与表单预填，校区由横幅芯片自选'
WHERE id = 136
  AND menu_code = 'organization_campus_accounts'
  AND deleted = 0;

DELETE FROM sys_role_menu
WHERE menu_id = 136;

-- 4) 菜单与页面说明里不再提「校区默认账号」
UPDATE sys_menu
SET remark = '校区与学期/教室管理/时段模板/节次明细四张页面的写操作共用这一个码，勾了即可写'
WHERE id = 116
  AND menu_code = 'organization_master_data_write';

UPDATE sys_menu
SET remark = '组织与场地：校区、教室、时段；目录不挂权限码，入口显隐由子页面节点决定'
WHERE id = 158
  AND menu_code = 'organization_facility';

UPDATE sys_list_config
SET page_json = JSON_SET(
        COALESCE(page_json, '{}'),
        '$.description',
        '校区决定教室与时间段的归属；学期是排课的周期维度，班级可以不挂学期。教室在「教室管理」，节次在「时段模板」。受限角色只能维护被授权的校区，此时「新增校区」不显示。'
    ),
    updated_at = CURRENT_TIMESTAMP
WHERE id = 1014
  AND resource_code = 'organization-campuses'
  AND deleted = 0;

UPDATE sys_list_config
SET page_json = JSON_SET(
        COALESCE(page_json, '{}'),
        '$.description',
        '学期是排课的周期维度，班级可以不挂学期；结束日期不能早于开始日期。校区决定教室与时间段的归属；教室在「教室管理」，节次在「时段模板」。'
    ),
    updated_at = CURRENT_TIMESTAMP
WHERE id = 1015
  AND resource_code = 'organization-terms'
  AND deleted = 0;

-- 5) 偏好表整体下线（本机 0 行；上线前先确认生产行数，必要时先备份再执行）
DROP TABLE IF EXISTS jp_user_campus_pref;

-- 半实施失败时从失败语句继续即可：DELETE/UPDATE 都带条件，重复执行结果一致；
-- DROP TABLE 已带 IF EXISTS。若因入向外键失败，先查 information_schema 确认来源再手工处理。
