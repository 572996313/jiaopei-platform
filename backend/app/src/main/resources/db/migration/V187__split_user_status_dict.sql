-- ============================================================================
-- V187：把「待激活」从通用状态拆到用户状态（教培侧）
--
-- 背景：V54 为了用户管理页能筛预建账号，把 pending_activation 塞进了
--       common_status。common_status 被角色、菜单、列表配置、数据源、字典等
--       十几个页面共用，结果所有页面的状态下拉都出现了「待激活」，新建角色/
--       账号的默认状态还会因为 sort_no 最小而落到 pending_activation。
--
-- 口径：common_status 只保留 active/disabled；新增 user_status
--       （active 启用 / disabled 停用 / pending_activation 待激活），
--       用户管理与小程序账号的状态引用在 V188 切过去。
--
-- 归属：sys_dict_type / sys_dict_item 都是底座表，本文件须与核心侧
--       cornerstone-core/src/main/resources/cornerstone/migration/V170__split_user_status_dict.sql
--       的 SQL 内容一字不差（core 基线从未种过 pending_activation，删除语句在
--       core 侧是 no-op，保留同一句是为了两份脚本可逐行对照）。
--
-- 生产兼容自查：纯 DML；INSERT ... SELECT + NOT EXISTS 保证重放幂等；
--   显式 id 取 990001~990003（当前两轨均空闲的高号段，避开雪花 ID）；
--   未使用 CTE / 窗口函数 / JSON_TABLE / IF() / PREPARE。
--   半实施失败处理：从失败语句起重跑即可，已存在的类型/条目会被 NOT EXISTS 跳过。
-- ============================================================================

INSERT IGNORE INTO `sys_dict_type`
    (`id`, `type_code`, `type_name`, `category`, `status`, `remark`, `deleted`)
VALUES
    (990001, 'user_status', '用户状态', '系统通用', 'active',
     '账号启用/停用/待激活状态，只服务用户与小程序的账号维护', 0);

SET @user_status_type_id = (
    SELECT `id` FROM `sys_dict_type` WHERE `type_code` = 'user_status' LIMIT 1
);

INSERT INTO `sys_dict_item`
    (`id`, `type_id`, `item_code`, `item_name`, `item_value`, `sort_no`, `status`, `remark`, `deleted`)
SELECT 990001, @user_status_type_id, 'active', '启用', 'active', 10, 'active', '可正常登录', 0
WHERE NOT EXISTS (
    SELECT 1 FROM `sys_dict_item`
    WHERE `type_id` = @user_status_type_id AND `item_code` = 'active'
);

INSERT INTO `sys_dict_item`
    (`id`, `type_id`, `item_code`, `item_name`, `item_value`, `sort_no`, `status`, `remark`, `deleted`)
SELECT 990002, @user_status_type_id, 'disabled', '停用', 'disabled', 20, 'active', '不可登录', 0
WHERE NOT EXISTS (
    SELECT 1 FROM `sys_dict_item`
    WHERE `type_id` = @user_status_type_id AND `item_code` = 'disabled'
);

INSERT INTO `sys_dict_item`
    (`id`, `type_id`, `item_code`, `item_name`, `item_value`, `sort_no`, `status`, `remark`, `deleted`)
SELECT 990003, @user_status_type_id, 'pending_activation', '待激活', 'pending_activation', 30, 'active',
       '预建账号，凭激活码自设密码后转启用', 0
WHERE NOT EXISTS (
    SELECT 1 FROM `sys_dict_item`
    WHERE `type_id` = @user_status_type_id AND `item_code` = 'pending_activation'
);

-- common_status 回归「启用/停用」；core 基线没有这一行，执行结果为空
DELETE i
FROM `sys_dict_item` i
JOIN `sys_dict_type` t ON t.`id` = i.`type_id`
WHERE t.`type_code` = 'common_status'
  AND i.`item_code` = 'pending_activation';
