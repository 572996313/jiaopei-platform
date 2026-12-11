-- ============================================================================
-- V176：学员档案/校区/学期页帮助收进列表配置 description
--
-- 背景：这三张配置化列表的宿主页面各自挂了一颗手写「帮助」按钮 + PageHelpDialog，
--       内容没有进配置。配置化列表已有统一通道：page_json.description 由
--       ConfigurableCrudPage 作为 note 传给 ConfigurableList，自动在工具栏生成
--       「帮助」按钮（圆形刷新左侧）并打开弹窗。本次把说明全部落到 description，
--       宿主删掉自铺按钮与弹窗。
--
-- 明细：
--       1) 学员档案 education-students：从 actions_json 摘掉 student-help 自定义动作
--          （原来点它只为打开手写弹窗），并把三段说明写进 description；description
--          原为空串。
--       2) 校区 organization-campuses：把原页面级帮助里的「学期关系 / 周边档案在哪」
--          并入已有 description，保留原有「受限角色」口径。
--       3) 学期 organization-terms：同上，并入「校区关系 / 周边档案在哪」，保留原有
--          「结束日期不能早于开始日期」口径。
--
-- 做法：description 用 \n 分段（前端按 pre-line 渲染换行）。
--       摘动作不按固定下标删除：用 JSON_SEARCH 找 student-help 的路径再 JSON_REMOVE，
--       管理员调整过按钮顺序也能命中；路径由 "$[n].action" 去掉 ".action" 得到 "$[n]"。
--       JSON_SEARCH 为 NULL 时整条 UPDATE 由 WHERE 守卫跳过，重放不会误删。
--
-- 归属：学员档案/校区/学期都是教培业务资源，只种在 app 侧迁移，不进核心侧镜像。
--
-- 兼容自查：纯 DML + MySQL 8 JSON 函数，无 DDL、无 CTE/窗口函数/IF()/PREPARE；
--          条件带 id+resource_code+deleted=0。
-- 半实施续跑：四条 UPDATE 相互独立且幂等，任一失败后重跑整脚本即可。
-- ============================================================================

-- 1) 摘掉学员档案的 student-help 动作（没有该动作时跳过）
UPDATE `sys_list_config`
SET `actions_json` = JSON_REMOVE(
        `actions_json`,
        REPLACE(
            JSON_UNQUOTE(JSON_SEARCH(`actions_json`, 'one', 'student-help', NULL, '$[*].action')),
            '.action',
            ''
        )
    ),
    `updated_at` = CURRENT_TIMESTAMP
WHERE `id` = 1004
  AND `resource_code` = 'education-students'
  AND `deleted` = 0
  AND JSON_SEARCH(`actions_json`, 'one', 'student-help', NULL, '$[*].action') IS NOT NULL;

-- 2) 学员档案：原手写弹窗的三段说明写进 description
UPDATE `sys_list_config`
SET `page_json` = JSON_SET(
        COALESCE(`page_json`, '{}'),
        '$.description',
        '档案与入班分开：本页只管学员本身。报名即入班，进班与报名渠道都在「分班与名册」维护。\n删除的影响：删除学员会连带影响在班记录，请先确认该学员已无在读班级。\n行上动线：「联系人」维护家长电话，「考勤」看这个孩子的出勤汇总，「在班」跳到名册看报过哪些班。'
    ),
    `updated_at` = CURRENT_TIMESTAMP
WHERE `id` = 1004
  AND `resource_code` = 'education-students'
  AND `deleted` = 0;

-- 3) 校区：并入原页面级帮助的跨卡片口径
UPDATE `sys_list_config`
SET `page_json` = JSON_SET(
        COALESCE(`page_json`, '{}'),
        '$.description',
        '校区决定教室与时间段的归属；学期是排课的周期维度，班级可以不挂学期。账号默认校区在「校区默认账号」维护，教室在「教室管理」，节次在「时段模板」。受限角色只能维护被授权的校区，此时「新增校区」不显示。'
    ),
    `updated_at` = CURRENT_TIMESTAMP
WHERE `id` = 1014
  AND `resource_code` = 'organization-campuses'
  AND `deleted` = 0;

-- 4) 学期：并入原页面级帮助的跨卡片口径
UPDATE `sys_list_config`
SET `page_json` = JSON_SET(
        COALESCE(`page_json`, '{}'),
        '$.description',
        '学期是排课的周期维度，班级可以不挂学期；结束日期不能早于开始日期。校区决定教室与时间段的归属；账号默认校区在「校区默认账号」维护，教室在「教室管理」，节次在「时段模板」。'
    ),
    `updated_at` = CURRENT_TIMESTAMP
WHERE `id` = 1015
  AND `resource_code` = 'organization-terms'
  AND `deleted` = 0;