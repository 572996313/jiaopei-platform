-- ============================================================================
-- 连表视图列表教学样板：班级名册宽表（v_class_roster）
-- 配套教程：docs/连表视图列表教程-班级名册.md
--
-- 这是一份【教学材料，不是 Flyway 迁移】：手工在目标库执行，给「模板管理」目录
-- 添一个参考案例。与 docs/examples/crm_customer_follow.sql 同一套路——
-- 演示资源不随迁移推到生产，实施人员照着它搭自己的连表列表。
--
-- 执行方式（二选一）：
--   mysql 客户端：mysql -h<host> -u<user> -p --default-character-set=utf8mb4 <库名> < 本文件
--   —— 必须带 --default-character-set=utf8mb4，否则中文会双重编码写库（存成乱码）；
--   图形工具：直接整文件执行（工具自管连接字符集）。
--
-- 全脚本四步：① 建视图 ② 注册列表资源 ③ 建菜单 ④ 授权。
-- 只依赖：库里有 jp_class_student / jp_student / jp_class / jp_campus 四张表。
--
-- 【零代码替代】配套教程第 2 步有两种方式：写实体存根 + Mapper（本脚本对应教程方式 A），
-- 或在「动态表管理」把本视图登记为只读视图（table_kind = VIEW_READONLY），
-- 然后跳过教程的存根部分，第 ③④ 步照旧。客户环境推荐零代码方式。
--
-- 兼容自查：CREATE OR REPLACE VIEW 是普通 DDL（MySQL 8 直接支持，可重复执行）；
--   INSERT 全部 IGNORE + 显式 id，重放不报错不重复；无 CTE / 窗口函数 / IF() / PREPARE。
-- ============================================================================


-- ----------------------------------------------------------------------------
-- 第 ① 步：建视图（DBA / 会写 SQL 的人）
--
-- 连表的全部智力都在这条 SELECT 里：名册 × 学员 × 班级 × 校区。
-- 四条编写铁律（缺一条，通用列表就会在运行期出问题）：
--   1) 每张参与表都要过滤 deleted=0——逻辑删除在视图层解决，实体存根就不用 @TableLogic；
--   2) 必须带出 institution_id——通用列表的机构收窄（ORG_SCOPE）往这一列写等值条件；
--   3) id 必须是稳定唯一键（这里用名册行 id）——视图没有主键，没有它 COUNT+LIMIT 翻页
--      会重复/丢行；默认排序也要把它压在最后兜底（见第 ② 步 defaultSorts 的 id）；
--   4) 可空维表用 LEFT JOIN（校区可为空）——用 JOIN 会把校区已删的名册行整行丢掉。
-- ----------------------------------------------------------------------------

CREATE OR REPLACE VIEW `v_class_roster` AS
SELECT
    cs.id            AS id,              -- 稳定唯一键 = 名册行 id
    cs.institution_id AS institution_id, -- 机构收窄列（ORG_SCOPE 依赖）
    cs.student_id    AS student_id,
    cs.class_id      AS class_id,
    cs.status        AS status,
    cs.channel       AS channel,
    cs.joined_at     AS joined_at,
    cs.left_at       AS left_at,
    cs.remark        AS remark,
    cs.created_at    AS created_at,
    s.student_no     AS student_no,      -- ↓ 从学员表带出
    s.student_name   AS student_name,
    c.class_code     AS class_code,      -- ↓ 从班级表带出
    c.class_name     AS class_name,
    c.campus_id      AS campus_id,
    cam.campus_name  AS campus_name      -- ↓ 从校区表带出（LEFT JOIN 可空）
FROM jp_class_student cs
JOIN jp_student s ON s.id = cs.student_id AND s.deleted = 0
JOIN jp_class  c ON c.id = cs.class_id  AND c.deleted = 0
LEFT JOIN jp_campus cam ON cam.id = c.campus_id AND cam.deleted = 0
WHERE cs.deleted = 0;


-- ----------------------------------------------------------------------------
-- 第 ② 步：注册列表资源（sys_list_config 一行）
--
-- 与单表资源的唯一区别就是 query_table 指向视图名 v_class_roster。
-- endpoint / query_meta_json / query_json / columns_json 的写法与单表完全一致——
-- 因为执行通道没变：还是 /system/lists/{resourceCode}/page + QueryWrapper。
--
-- id 取 1030：sys_list_config.id 无自增，小号段留给种子与既有业务资源，教学样板
-- 从 1030 起（执行前 SELECT 确认空闲）。
-- ----------------------------------------------------------------------------

INSERT IGNORE INTO `sys_list_config`
    (`id`, `resource_code`, `resource_name`, `menu_code`, `endpoint`, `query_table`,
     `data_scope_resource_key`, `query_meta_json`, `page_size`,
     `columns_json`, `query_json`, `actions_json`, `form_json`, `page_json`, `dialog_json`,
     `status`, `remark`, `deleted`)
VALUES
(1030, 'demo-class-roster-view', '班级名册宽表（连表视图样板）', 'demo_roster_view',
 '/system/lists/demo-class-roster-view/page', 'v_class_roster',
 -- data_scope_resource_key 留空 = 不做校区/班级白名单收窄（演示从简）；
 -- 生产上的连表列表如果跟原始表一样受数据范围管，就填原表的数据范围键
 NULL,
 -- ORG_SCOPE：按登录机构收窄；defaultSorts 末位压 id——视图翻页稳定性的兜底铁律
 '{"fixedFilters":[{"type":"ORG_SCOPE","subject":"名册"}],"defaultSorts":[{"field":"joinedAt","order":"desc"},{"field":"id","order":"desc"}]}',
 20,
 '[
   {"prop":"studentName","label":"学员姓名","width":120,"fixed":"left","sortable":true},
   {"prop":"studentNo","label":"学号","width":150,"fixed":"left","sortable":true},
   {"prop":"className","label":"班级","minWidth":180,"sortable":true,"showOverflowTooltip":true},
   {"prop":"campusName","label":"校区","width":140,"emptyText":"未挂校区","sortable":true},
   {"prop":"status","label":"在班状态","width":100,"type":"map","emptyText":"-","sortable":true,"valueMap":{"active":"在班","quit":"退班","graduated":"结业","reserved":"预占","suspended":"停班","left":"已离班"},"tagTypeMap":{"active":"success","quit":"info","graduated":"success","reserved":"warning","suspended":"warning","left":"info"}},
   {"prop":"channel","label":"来源渠道","width":130,"type":"dict","dictType":"enrollment_channel","sortable":true},
   {"prop":"joinedAt","label":"入班日期","width":130,"sortable":true},
   {"prop":"leftAt","label":"离班日期","width":130,"sortable":true},
   {"prop":"remark","label":"备注","minWidth":180,"showOverflowTooltip":true}
 ]',
 -- keyword 声明 keywordFields=[studentNo,studentName]：在视图列上照常工作，
 -- 因为关键字匹配只是往 wrapper 追加 OR LIKE，不关心 FROM 后面是表还是视图
 '[
   {"field":"keyword","label":"关键字","type":"input","operator":"eq","placeholder":"学号/姓名","keywordFields":["studentNo","studentName"]},
   {"field":"campusName","label":"校区","type":"input","operator":"contains","placeholder":"按校区名称模糊匹配"},
   {"field":"status","label":"在班状态","type":"select","operator":"eq","placeholder":"全部状态","options":[{"label":"在班","value":"active"},{"label":"退班","value":"quit"},{"label":"结业","value":"graduated"},{"label":"预占","value":"reserved"},{"label":"停班","value":"suspended"},{"label":"已离班","value":"left"}]},
   {"field":"channel","label":"来源渠道","type":"dict-select","dictType":"enrollment_channel","operator":"in","placeholder":"全部渠道"},
   {"field":"joinedAt","label":"入班日期","type":"daterange"}
 ]',
 -- 只读列表：视图不能增删改，不配任何写按钮（连「编辑」弹窗也不配）
 '[]',
 NULL,
 -- 页面说明写给打开页面的同事：这页数据从哪来、为什么只读
 '{"paged": true, "selectable": false, "emptyText": "当前筛选范围下暂无名册数据。", "description": "教学样板：连表视图列表。数据来自视图 v_class_roster（名册 × 学员 × 班级 × 校区四表连接，见 docs/连表视图列表教程-班级名册.md）。视图只读，增删改请到「分班与名册」页操作。"}',
 NULL,
 'active', '模板管理-连表视图教学样板（v_class_roster）', 0);


-- ----------------------------------------------------------------------------
-- 第 ③ 步：建菜单（挂在「模板管理」目录下）
--
-- component 用通用模板 configurable-list，页面零前端代码。
-- 父目录 id = 2130649543507759106（模板管理，本机库已有）。
-- ----------------------------------------------------------------------------

INSERT IGNORE INTO `sys_menu`
    (`id`, `portal`, `parent_id`, `menu_code`, `menu_name`, `path`, `component`, `props_json`,
     `menu_type`, `sort_no`, `status`, `deleted`)
VALUES
(2138000000000000001, 'admin', 2130649543507759106, 'demo_roster_view', '连表视图名册（样板）',
 '/demo/class-roster-view', 'configurable-list',
 '{"resourceCode":"demo-class-roster-view"}', 'menu', 98, 'active', 0);


-- ----------------------------------------------------------------------------
-- 第 ④ 步：授权（给平台管理员角色，id=1）
--
-- 通用列表资源的接口绑定不用手工插 sys_feature_api：后端启动时
-- GenericListBindingBootstrap 会按 menu_code 自动补绑（幂等）。
-- 这里只需要把菜单节点授给角色。
-- ----------------------------------------------------------------------------

INSERT IGNORE INTO `sys_role_menu` (`id`, `role_id`, `menu_id`, `deleted`)
VALUES (2138000000000000090, 1, 2138000000000000001, 0);
