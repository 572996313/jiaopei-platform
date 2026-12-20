-- V207：状态口径统一——实体状态列只留 启用(active)/停用(disabled) 两档
-- 决策（2026-12-20，AGENTS「状态口径」节同步成文）：基座状态只内置启用/停用；
--   规划中/草稿/归档/暂停/已关闭/空闲/占用/维护/停办之类的"摆设状态"全部取消——
--   实体不用了就是停用，删除走 deleted 逻辑删除，状态列不承担"下线/墓碑"职责。
-- 保留域（本次不碰）：公告 draft/published/recalled、通知 notice_status pending/resolved、
--   课次 lesson_status、考勤 attendance_status、名册 jp_class_student、学员 student_status、
--   教师 teacher_status、消息双轨、台账 active=在收/settled=已结清、批次 completed/rolled_back、
--   user_status 的 pending_activation。
-- 改动面：9 张 inactive 表归一为 disabled；campus/class/term/classroom 的摆设值收敛；
--   13 列 DDL 默认值与注释对齐；列表配置/表单配置 JSON 里的旧值选项替换。
-- 同批代码：基座 CommonStatus 常量+校验、education/organization 归一、前端渲染器与小程序映射。

-- ============ 1) 数据归一：inactive → disabled（启停语义的第二套取值，9 张表） ============
UPDATE jp_time_slot          SET status = 'disabled' WHERE status = 'inactive';
UPDATE jp_time_slot_template SET status = 'disabled' WHERE status = 'inactive';
UPDATE jp_class_teacher      SET status = 'disabled' WHERE status = 'inactive';
UPDATE jp_schedule_plan      SET status = 'disabled' WHERE status = 'inactive';
UPDATE jp_schedule_rule      SET status = 'disabled' WHERE status = 'inactive';
UPDATE jp_course             SET status = 'disabled' WHERE status = 'inactive';
UPDATE jp_class_type         SET status = 'disabled' WHERE status = 'inactive';
UPDATE jp_course_category    SET status = 'disabled' WHERE status = 'inactive';
-- PC 端家长联系人历史写 inactive、DTO 注释写 disabled，两值并存（见小程序 detail.vue 注释），一并归一
UPDATE jp_student_parent     SET status = 'disabled' WHERE status = 'inactive';

-- ============ 2) 数据归一：生命周期摆设状态收敛为启停 ============
-- 校区：规划中→启用；暂停中/已关闭→停用
UPDATE jp_campus SET status = 'active'   WHERE status = 'planning';
UPDATE jp_campus SET status = 'disabled' WHERE status IN ('suspended', 'closed');
-- 班级：规划中→启用（新建即启用）；停办/已结课→停用
UPDATE jp_class SET status = 'active'   WHERE status = 'planning';
UPDATE jp_class SET status = 'disabled' WHERE status IN ('inactive', 'closed');
-- 学期：草稿→启用（新建即启用）；归档→停用
UPDATE jp_term SET status = 'active'   WHERE status = 'draft';
UPDATE jp_term SET status = 'disabled' WHERE status = 'archived';
-- 教室：空闲/占用→启用；维护中→停用（维护=不可用）
UPDATE jp_classroom SET status = 'active'   WHERE status IN ('idle', 'occupied');
UPDATE jp_classroom SET status = 'disabled' WHERE status = 'maintenance';
-- 菜单墓碑行：V109/V201 迁移曾用 status='inactive' 标记"页面下线"，行本身 deleted=1 不参与查询；
-- 新口径下 inactive 这个值在全库不复存在，统一归为 disabled（下线语义由 deleted 承担）
UPDATE sys_menu SET status = 'disabled' WHERE status = 'inactive';

-- ============ 3) DDL：默认值与列注释对齐（MODIFY 保持原类型/NULL/字符集不变） ============
ALTER TABLE jp_campus           MODIFY COLUMN `status` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'active' COMMENT '状态(active=启用,disabled=停用)';
ALTER TABLE jp_class            MODIFY COLUMN `status` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'active' COMMENT '状态(active=启用,disabled=停用)';
ALTER TABLE jp_class_teacher    MODIFY COLUMN `status` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'active' COMMENT '状态(active=启用,disabled=停用;停用后不计入班级任课教师)';
ALTER TABLE jp_class_type       MODIFY COLUMN `status` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'active' COMMENT '状态(active=启用,disabled=停用)';
ALTER TABLE jp_classroom        MODIFY COLUMN `status` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'active' COMMENT '状态(active=启用,disabled=停用)';
ALTER TABLE jp_course           MODIFY COLUMN `status` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'active' COMMENT '状态(active=启用,disabled=停用)';
ALTER TABLE jp_course_category  MODIFY COLUMN `status` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'active' COMMENT '状态(active=启用,disabled=停用)';
ALTER TABLE jp_student_parent   MODIFY COLUMN `status` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'active' COMMENT '状态(active=启用,disabled=停用)';
ALTER TABLE jp_term             MODIFY COLUMN `status` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'active' COMMENT '状态(active=启用,disabled=停用)';
ALTER TABLE jp_time_slot        MODIFY COLUMN `status` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'active' COMMENT '状态(active=启用,disabled=停用)';
ALTER TABLE jp_time_slot_template MODIFY COLUMN `status` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'active' COMMENT '状态(active=启用,disabled=停用)';
ALTER TABLE jp_schedule_plan    MODIFY COLUMN `status` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'active' COMMENT '计划状态(active=启用,disabled=停用;停用仅停止展开,不影响已生成课次)';
ALTER TABLE jp_schedule_rule    MODIFY COLUMN `status` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'active' COMMENT '规则状态(active=启用,disabled=停用;停用不参与校验)';

-- ============ 4) 列表配置 query_json：状态筛选选项替换 ============
-- 4.1 班级页四档筛选整体替换（先做精确整体替换，避免与 4.2 的通用替换互相打架）
UPDATE sys_list_config SET query_json = REPLACE(query_json,
    '[{"label":"规划中","value":"planning"},{"label":"启用","value":"active"},{"label":"停用","value":"inactive"},{"label":"已结课","value":"closed"}]',
    '[{"label":"启用","value":"active"},{"label":"停用","value":"disabled"}]')
WHERE deleted = 0 AND resource_code = 'education-classes';
-- 4.2 其余页面的 inactive 选项通用替换（课程/节次等；若生产上有人改过这段配置则精确替换不生效，
--     这条通用替换按相同 token 兜底；两者都没命中的极端漂移只是留下匹配不到任何数据的旧选项，无害）
UPDATE sys_list_config SET query_json = REPLACE(query_json,
    '{"label":"停用","value":"inactive"}', '{"label":"停用","value":"disabled"}')
WHERE deleted = 0 AND query_json LIKE '%"value":"inactive"%';
-- 4.3 旧版 form_json（已被 dialog_json.formKey 取代、运行时忽略）顺手清一遍，免得留误导性配置
UPDATE sys_list_config SET form_json = REPLACE(form_json,
    '{"label":"停用","value":"inactive"}', '{"label":"停用","value":"disabled"}')
WHERE deleted = 0 AND form_json LIKE '%"value":"inactive"%';

-- ============ 5) 表单配置 config_json：弹窗状态下拉替换 ============
-- 5.1 班级弹窗：四档→两档，默认值 planning→active
UPDATE sys_form_config SET config_json = REPLACE(config_json,
    '[{"label":"规划中","value":"planning"},{"label":"启用","value":"active"},{"label":"停用","value":"inactive"},{"label":"已结课","value":"closed"}]',
    '[{"label":"启用","value":"active"},{"label":"停用","value":"disabled"}]')
WHERE deleted = 0 AND form_key = 'education-classes:dialog';
UPDATE sys_form_config SET config_json = REPLACE(config_json,
    '"defaultValue":"planning"', '"defaultValue":"active"')
WHERE deleted = 0 AND form_key = 'education-classes:dialog';
-- 5.2 教室弹窗：空闲/占用/维护→启停，默认值 idle→active
UPDATE sys_form_config SET config_json = REPLACE(config_json,
    '[{"label":"空闲","value":"idle"},{"label":"占用","value":"occupied"},{"label":"维护","value":"maintenance"}]',
    '[{"label":"启用","value":"active"},{"label":"停用","value":"disabled"}]')
WHERE deleted = 0 AND form_key = 'organization-classrooms:dialog';
UPDATE sys_form_config SET config_json = REPLACE(config_json,
    '"defaultValue":"idle"', '"defaultValue":"active"')
WHERE deleted = 0 AND form_key = 'organization-classrooms:dialog';
-- 5.3 校区弹窗：规划中/启用中/暂停中→启停
UPDATE sys_form_config SET config_json = REPLACE(config_json,
    '[{"label":"规划中","value":"planning"},{"label":"启用中","value":"active"},{"label":"暂停中","value":"suspended"}]',
    '[{"label":"启用","value":"active"},{"label":"停用","value":"disabled"}]')
WHERE deleted = 0 AND form_key = 'organization-campuses:dialog';
-- 5.4 学期弹窗：启用/草稿/归档→启停
UPDATE sys_form_config SET config_json = REPLACE(config_json,
    '[{"label":"启用","value":"active"},{"label":"草稿","value":"draft"},{"label":"归档","value":"archived"}]',
    '[{"label":"启用","value":"active"},{"label":"停用","value":"disabled"}]')
WHERE deleted = 0 AND form_key = 'organization-terms:dialog';
-- 5.5 其余弹窗的 inactive 选项通用替换（课程/班型/节次弹窗；放在 5.1 之后，避免把班级弹窗的精确替换目标提前改掉）
UPDATE sys_form_config SET config_json = REPLACE(config_json,
    '{"label":"停用","value":"inactive"}', '{"label":"停用","value":"disabled"}')
WHERE deleted = 0 AND config_json LIKE '%"value":"inactive"%';

-- 半实施失败时按序手工续跑：以上 1)→2)→3)→4)→5) 各语句均幂等
-- （UPDATE 只命中目标值；REPLACE 精确匹配不到即不改；MODIFY 重复执行结果相同）。
