-- ============================================================================
-- V193：新增「列表按钮菜单分组」字典类型（底座槽位，条目由各项目自种）
--
-- 背景：列表页工具栏按钮分区（sys_list_config.actions_json[].group）里，primary/inline
--       是引擎内置分区（渲染语义固定）；其余任意键都是下拉菜单分组。菜单分组的候选键
--       与中文显示名与业务相关、项目间各不相同，不写死在编辑器代码里，收进系统字典
--       list_action_group（条目名=菜单名、条目值=分组键），项目在「字典管理」按需维护。
--       配置里写了字典没有的键也能用：菜单名回退 more→「更多」、其余回退键名。
--
-- 口径：本文件只建字典类型（空槽位），不种条目——具体条目（如业务菜单/更多菜单）是
--       项目数据，由各项目自己的 app 迁移种（教培侧见
--       app/src/main/resources/db/migration/V226__seed_list_action_group_dict.sql）。
--       前端消费方：ConfigurableList 渲染菜单分组名、ListConfigEditor 分区下拉候选。
--
-- 幂等护栏：INSERT ... SELECT + NOT EXISTS，按 type_code 判重，重放无副作用。
--
-- 生产兼容自查：纯 DML；显式 id 取 990002（当前两轨均空闲的高号段，避开雪花 ID；
--   990001 已被 V170/V187 的 user_status 占用）；未使用 CTE/窗口函数/JSON_TABLE/IF()/
--   PREPARE/MariaDB IF EXISTS。半实施失败处理：从失败语句起重跑即可。
-- ============================================================================

INSERT INTO `sys_dict_type`
    (`id`, `type_code`, `type_name`, `category`, `status`, `remark`, `deleted`)
SELECT 990002, 'list_action_group', '列表按钮菜单分组', '系统通用', 'active',
       '工具栏自定义菜单分组(group)的键与显示名；primary/inline 为引擎内置分区，不经字典', 0
WHERE NOT EXISTS (
    SELECT 1 FROM `sys_dict_type` WHERE `type_code` = 'list_action_group'
);
