-- ============================================================================
-- V134：公告中心改为可配置列表（sys_list_config 新增一行）
--
-- 背景：公告中心原为手写表格 + 手写筛选 + 手写分页，本次改为「配置 + 宿主」：
--       列 / 查询条件 / 按钮来自本行配置，新建/编辑表单、详情、模板维护、小程序码
--       仍是代码侧的弹窗（表单要套模板、试算触达人数、按校区/班级限定范围，配置装不下）。
--
-- 归属：公告是本项目的业务概念（教师/学员家长/校区/班级），只种在 app 侧 db/migration，
--       不镜像进底座 cornerstone/migration——底座基线不带行业词汇（ExternalIdVocabularyGuardTest）。
--
-- 状态动作口径：草稿可编辑/发布/删除，已发布只能撤回，三种状态都能查看。
--               配置只声明按钮，行级显隐由宿主 ActionHandler.visible 按行状态给出。
--
-- 兼容自查：纯 DML，无 DDL、无 CTE/窗口函数/IF()/PREPARE；INSERT IGNORE + 显式 id，
--          唯一键 (resource_code, deleted)，整脚本重放结果一致。
--          id 取 1010：接在 1004~1009 之后顺延。
-- ============================================================================

INSERT IGNORE INTO `sys_list_config`
    (`id`, `resource_code`, `resource_name`, `endpoint`, `page_size`,
     `columns_json`, `query_json`, `actions_json`, `form_json`, `page_json`, `dialog_json`,
     `status`, `remark`, `deleted`)
VALUES
(1010, 'education-announcements', '公告中心', '/education/announcements/page', 20,
 '[
   {"prop":"title","label":"标题","minWidth":240,"fixed":"left","sortable":true,"renderer":"announcementTitle"},
   {"prop":"typeCode","label":"类型","width":120,"type":"dict","dictType":"announcement_type","sortable":true},
   {"prop":"status","label":"状态","width":100,"sortable":true,"renderer":"announcementStatus"},
   {"prop":"audienceCodes","label":"接收对象","minWidth":180,"renderer":"announcementAudience"},
   {"prop":"campusScope","label":"范围","minWidth":150,"renderer":"announcementScope"},
   {"prop":"receiverTotal","label":"阅读进度","width":150,"align":"right","renderer":"announcementReadProgress"},
   {"prop":"publishedAt","label":"发布 / 撤回","minWidth":170,"sortable":true,"renderer":"announcementPublishMeta"}
 ]',
 '[
   {"field":"status","label":"状态","type":"select","placeholder":"全部","options":[{"label":"草稿","value":"draft"},{"label":"已发布","value":"published"},{"label":"已撤回","value":"recalled"}]},
   {"field":"typeCode","label":"类型","type":"dict-select","dictType":"announcement_type","placeholder":"全部"},
   {"field":"audienceCode","label":"接收对象","type":"select","placeholder":"全部","options":[{"label":"教师","value":"teacher"},{"label":"学员家长","value":"parent"},{"label":"全部登录账号","value":"account"}]},
   {"field":"keyword","label":"关键字","type":"input","placeholder":"标题关键字"}
 ]',
 '[
   {"action":"announcement-create","label":"新建公告","position":"toolbar","buttonType":"primary","permission":"announcement:write","actionType":"custom"},
   {"action":"announcement-templates","label":"模板维护","position":"toolbar","actionType":"custom"},
   {"action":"announcement-detail","label":"查看","position":"row","buttonType":"primary","actionType":"custom"},
   {"action":"announcement-edit","label":"编辑","position":"row","buttonType":"primary","permission":"announcement:write","actionType":"custom"},
   {"action":"announcement-publish","label":"发布","position":"row","buttonType":"primary","permission":"announcement:write","actionType":"custom"},
   {"action":"announcement-delete","label":"删除","position":"row","buttonType":"danger","permission":"announcement:write","actionType":"custom"},
   {"action":"announcement-recall","label":"撤回","position":"row","buttonType":"danger","permission":"announcement:write","actionType":"custom"}
 ]',
 NULL,
 '{"emptyText":"当前筛选范围下还没有公告。新建一条草稿后，用「发布」才会让接收端看到。","description":"公告是人工撰写、按范围广播的单向通知，与系统自动产生的课次变动提示不是一回事。发布后正文冻结：要改内容请撤回后另建一条，已发布与已撤回的记录都不再变动。阅读进度的分母在发布时冻结（= 当时解析出的接收人数），之后教师离职、学员退班都不会改分母，所以「未读」里可能包含已经收不到消息的人。撤回只让接收端立刻看不见，接收记录仍然留着。"}',
 NULL,
 'active', '教务-公告中心列表（配置化）', 0);
