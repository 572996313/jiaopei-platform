-- ============================================================================
-- V226：新增「列表按钮菜单分组」字典类型并种教培起步条目
--
-- 背景：列表页工具栏按钮分区（sys_list_config.actions_json[].group）里，primary/inline
--       是引擎内置分区（渲染语义固定）；其余任意键都是下拉菜单分组。菜单分组的候选键
--       与中文显示名与业务相关、项目间各不相同，不写死在编辑器代码里，收进系统字典
--       list_action_group（条目名=菜单名、条目值=分组键），在「字典管理」按需增删改。
--       配置里写了字典没有的键也能用：菜单名回退 more→「更多」、其余回退键名。
--
-- 归属：字典类型是底座槽位，本文件的第一段与核心侧
--       cornerstone-core/src/main/resources/cornerstone/migration/V193__seed_list_action_group_dict.sql
--       内容一致；**条目是项目数据、只在教培侧种**——底座基线禁含教培语义词
--       （ExternalIdVocabularyGuardTest 拦着），且条目本就该按项目业务调整，
--       故 core 侧只有空槽位，两份脚本不是一字不差的姊妹篇。
--
-- 条目（起步建议，后续在字典页自行调整）：
--   business = 业务菜单   —— 教培页面通用的业务动作分组
--   teacher  = 教师菜单   —— 面向教师角色的动作分组
--   more     = 更多菜单   —— 兜底分组（运行时对 more 键另有「更多」缺省名）
--
-- 前端消费方：ConfigurableList 渲染菜单分组名、ListConfigEditor 分区下拉候选。
--
-- 幂等护栏：INSERT ... SELECT + NOT EXISTS，类型按 type_code、条目按 type_id+item_code
--   判重，重放无副作用。
--
-- 生产兼容自查：纯 DML；显式 id 取 990002（类型，当前两轨均空闲的高号段，避开雪花 ID；
--   990001 已被 V187 的 user_status 占用）与 990004~990006（条目，990001~990003 已被
--   user_status 条目占用）；未使用 CTE/窗口函数/JSON_TABLE/IF()/PREPARE/MariaDB IF EXISTS。
--   半实施失败处理：从失败语句起重跑即可，已存在的类型/条目会被 NOT EXISTS 跳过。
-- ============================================================================

-- 1) 字典类型（与 core V193 同一段）
INSERT INTO `sys_dict_type`
    (`id`, `type_code`, `type_name`, `category`, `status`, `remark`, `deleted`)
SELECT 990002, 'list_action_group', '列表按钮菜单分组', '系统通用', 'active',
       '工具栏自定义菜单分组(group)的键与显示名；primary/inline 为引擎内置分区，不经字典', 0
WHERE NOT EXISTS (
    SELECT 1 FROM `sys_dict_type` WHERE `type_code` = 'list_action_group'
);

SET @list_action_group_type_id = (
    SELECT `id` FROM `sys_dict_type` WHERE `type_code` = 'list_action_group' LIMIT 1
);

-- 2) 起步条目：条目名=菜单名、条目值=分组键；排序即下拉候选顺序
INSERT INTO `sys_dict_item`
    (`id`, `type_id`, `item_code`, `item_name`, `item_value`, `sort_no`, `status`, `remark`, `deleted`)
SELECT 990004, @list_action_group_type_id, 'business', '业务菜单', 'business', 10, 'active',
       '教培页面通用的业务动作分组', 0
WHERE NOT EXISTS (
    SELECT 1 FROM `sys_dict_item`
    WHERE `type_id` = @list_action_group_type_id AND `item_code` = 'business'
);

INSERT INTO `sys_dict_item`
    (`id`, `type_id`, `item_code`, `item_name`, `item_value`, `sort_no`, `status`, `remark`, `deleted`)
SELECT 990005, @list_action_group_type_id, 'teacher', '教师菜单', 'teacher', 20, 'active',
       '面向教师角色的动作分组', 0
WHERE NOT EXISTS (
    SELECT 1 FROM `sys_dict_item`
    WHERE `type_id` = @list_action_group_type_id AND `item_code` = 'teacher'
);

INSERT INTO `sys_dict_item`
    (`id`, `type_id`, `item_code`, `item_name`, `item_value`, `sort_no`, `status`, `remark`, `deleted`)
SELECT 990006, @list_action_group_type_id, 'more', '更多菜单', 'more', 30, 'active',
       '兜底分组（运行时对 more 键另有「更多」缺省名）', 0
WHERE NOT EXISTS (
    SELECT 1 FROM `sys_dict_item`
    WHERE `type_id` = @list_action_group_type_id AND `item_code` = 'more'
);
